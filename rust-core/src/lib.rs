//! Stateless RFCOMM packet codec for Anker Soundcore R50i (Model A3949).
//!
//! Frame layout:
//! - Outbound (`0x08 0xee 0x00 0x00 0x00`): `[dir(5), cmd(2), len_le(2), body(N), checksum(1)]`
//! - Inbound  (`0x09 0xff 0x00 0x00 0x01`): `[dir(5), cmd(2), len_le(2), body(N), checksum(1)]`
//! - Checksum: wrapping 8-bit sum of all preceding bytes in the frame.

uniffi::setup_scaffolding!();

const OUTBOUND_HEADER: [u8; 5] = [0x08, 0xee, 0x00, 0x00, 0x00];
const INBOUND_HEADER: [u8; 5] = [0x09, 0xff, 0x00, 0x00, 0x01];
const FRAME_OVERHEAD: usize = 10; // 5 header + 2 cmd + 2 len + 1 checksum

const CMD_REQUEST_STATE: [u8; 2] = [0x01, 0x01];
const CMD_SET_TOUCH_TONE: [u8; 2] = [0x01, 0x83];
const CMD_SET_GAMING_MODE: [u8; 2] = [0x01, 0x87];
const CMD_SET_EQ_DRC: [u8; 2] = [0x02, 0x83];
const CMD_SET_BUTTON: [u8; 2] = [0x04, 0x81];
const CMD_FIND_EARBUD: [u8; 2] = [0x10, 0x89];

const EQ_OFFSET: i16 = 120;
const EQ_MIN_GAIN: i8 = -60;
const EQ_MAX_GAIN: i8 = 60;
const EQ_CUSTOM_PRESET_ID: u16 = 0xFEFE;

/// A3949 factory presets matching OpenSCQ30 `common_settings_type_2`.
const FACTORY_PRESETS: &[(u16, [i8; 8])] = &[
    (0x0000, [0, 0, 0, 0, 0, 0, 0, 0]),          // Soundcore Signature
    (0x0001, [40, 10, 20, 20, 40, 40, 40, 20]),  // Acoustic
    (0x0002, [40, 30, 10, 0, 0, 0, 0, 0]),       // BassUp (Bass Booster)
    (0x0005, [-30, 20, 40, 40, 30, 20, 0, -20]), // Podcast
    (0x0009, [-20, -20, -10, 0, 0, 0, -20, -20]), // Flat
    (0x0014, [-20, -20, -20, -10, 10, 20, 20, 40]), // Treble Booster
];

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum TouchAction {
    VolumeUp,
    VolumeDown,
    PlayPause,
    NextTrack,
    PreviousTrack,
    VoiceAssistant,
    GamingMode,
    None,
}

impl TouchAction {
    fn from_nibble(nibble: u8) -> Self {
        match nibble & 0x0F {
            0x00 => Self::VolumeUp,
            0x01 => Self::VolumeDown,
            0x02 => Self::PreviousTrack,
            0x03 => Self::NextTrack,
            0x05 => Self::VoiceAssistant,
            0x06 => Self::PlayPause,
            0x09 => Self::GamingMode,
            _ => Self::None,
        }
    }

    const fn to_nibble(self) -> u8 {
        match self {
            Self::VolumeUp => 0x00,
            Self::VolumeDown => 0x01,
            Self::PreviousTrack => 0x02,
            Self::NextTrack => 0x03,
            Self::VoiceAssistant => 0x05,
            Self::PlayPause => 0x06,
            Self::GamingMode => 0x09,
            Self::None => 0x0F,
        }
    }

    const fn to_tws_byte(self) -> u8 {
        let n = self.to_nibble();
        (n << 4) | n
    }
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct TouchConfig {
    pub left_single_tap: TouchAction,
    pub right_single_tap: TouchAction,
    pub left_double_tap: TouchAction,
    pub right_double_tap: TouchAction,
    pub left_hold: TouchAction,
    pub right_hold: TouchAction,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct R50iState {
    pub left_battery: u8,
    pub right_battery: u8,
    pub is_gaming_mode: bool,
    pub prompt_tones: bool,
    pub firmware_version: String,
    pub eq_gains: Vec<i8>,
    pub touch_mappings: TouchConfig,
}

#[inline]
fn checksum(data: &[u8]) -> u8 {
    data.iter().fold(0u8, |acc, &b| acc.wrapping_add(b))
}

fn encode_frame(cmd: [u8; 2], body: &[u8]) -> Vec<u8> {
    let total_len = FRAME_OVERHEAD + body.len();
    let mut out = Vec::with_capacity(total_len);
    out.extend_from_slice(&OUTBOUND_HEADER);
    out.extend_from_slice(&cmd);
    out.extend_from_slice(&(total_len as u16).to_le_bytes());
    out.extend_from_slice(body);
    out.push(checksum(&out));
    out
}

#[inline]
fn decode_battery(raw: u8) -> u8 {
    match raw {
        0..=5 => raw * 20,
        6..=100 => raw,
        _ => 255, // 255 = bud disconnected / unavailable
    }
}

fn decode_firmware(left: &[u8], right: &[u8]) -> String {
    let parse_slice = |s: &[u8]| -> Option<String> {
        if s.len() == 5 && s.iter().all(|&b| b.is_ascii_digit() || b == b'.') {
            std::str::from_utf8(s).ok().map(str::to_owned)
        } else {
            None
        }
    };
    parse_slice(left)
        .or_else(|| parse_slice(right))
        .unwrap_or_else(|| String::from("--.--"))
}

/// Applies Soundcore's 8-band Dynamic Range Compression (DRC) curve used by `0x02 0x83`.
fn apply_drc(bands_10: &[i16; 10]) -> [i16; 10] {
    const SMALLER_COEFFICIENT: f64 = 0.85;
    const LARGER_COEFFICIENT: f64 = 0.95;
    const BAND_COEFFICIENTS: [[f64; 8]; 8] = [
        [
            1.26,
            -0.71 * SMALLER_COEFFICIENT,
            0.177,
            -0.0494,
            0.0345,
            -0.0197,
            0.0075,
            -0.00217,
        ],
        [
            -0.71 * SMALLER_COEFFICIENT,
            1.73 * LARGER_COEFFICIENT,
            0.0,
            0.204,
            -0.068,
            0.045,
            -0.0235,
            0.0075,
        ],
        [
            0.177,
            -0.81 * SMALLER_COEFFICIENT,
            1.73 * LARGER_COEFFICIENT,
            -0.81 * SMALLER_COEFFICIENT,
            0.208,
            -0.07,
            0.045,
            -0.0197,
        ],
        [
            -0.0494,
            0.204,
            0.0,
            1.73 * LARGER_COEFFICIENT,
            -0.82 * SMALLER_COEFFICIENT,
            0.208,
            -0.068,
            0.0345,
        ],
        [
            0.0345,
            -0.068,
            0.208,
            -0.82 * SMALLER_COEFFICIENT,
            1.73 * LARGER_COEFFICIENT,
            0.0,
            0.204,
            -0.0494,
        ],
        [
            -0.0197,
            0.045,
            -0.07,
            0.208,
            -0.81 * SMALLER_COEFFICIENT,
            1.73 * LARGER_COEFFICIENT,
            -0.81 * SMALLER_COEFFICIENT,
            0.177,
        ],
        [
            0.0075,
            -0.0235,
            0.045,
            -0.068,
            0.204,
            0.0,
            1.83 * LARGER_COEFFICIENT,
            -0.71 * SMALLER_COEFFICIENT,
        ],
        [
            -0.00217,
            0.0075,
            -0.0197,
            0.0345,
            -0.0494,
            0.177,
            -0.71 * SMALLER_COEFFICIENT,
            1.5,
        ],
    ];

    let mut adj = [0.0f64; 8];
    for (i, dst) in adj.iter_mut().enumerate() {
        *dst = bands_10[i] as f64 / 10.0;
    }

    let lows_subtraction = adj[2] * 0.81 * SMALLER_COEFFICIENT;
    let highs_subtraction = adj[5] * 0.81 * SMALLER_COEFFICIENT;

    let mut out = [0i16; 10];
    for (band_idx, coeffs) in BAND_COEFFICIENTS.iter().enumerate() {
        let mut sum = 0.0f64;
        for (idx, &val) in adj.iter().enumerate() {
            if (band_idx == 1 || band_idx == 3) && idx == 2 {
                sum -= lows_subtraction;
            } else if (band_idx == 4 || band_idx == 6) && idx == 5 {
                sum -= highs_subtraction;
            } else {
                sum += val * coeffs[idx];
            }
        }
        out[band_idx] = sum.round() as i16;
    }
    out[8] = 0;
    out[9] = -120;
    out
}

#[inline]
fn encode_eq_byte(gain_tenths_db: i16) -> u8 {
    (gain_tenths_db.clamp(-120, 134) + EQ_OFFSET) as u8
}

/// Parses a complete inbound `0x09 0xff` Soundcore A3949 state update frame (`0x01 0x01`).
#[uniffi::export]
pub fn parse_incoming_packet(bytes: Vec<u8>) -> Option<R50iState> {
    if bytes.len() < FRAME_OVERHEAD || bytes[..5] != INBOUND_HEADER {
        return None;
    }

    let declared_len = u16::from_le_bytes([bytes[7], bytes[8]]) as usize;
    if declared_len < FRAME_OVERHEAD || declared_len > bytes.len() {
        return None;
    }

    let frame = &bytes[..declared_len];
    if checksum(&frame[..declared_len - 1]) != frame[declared_len - 1] {
        return None;
    }

    let cmd = [frame[5], frame[6]];
    if cmd != CMD_REQUEST_STATE {
        return None;
    }

    let body = &frame[9..declared_len - 1];
    // A3949StateUpdatePacket requires at least 73 bytes (offsets 0..=72).
    if body.len() < 73 {
        return None;
    }

    let tws_connected = body[1] != 0;
    let left_battery = decode_battery(body[2]);
    let right_battery = decode_battery(body[3]);
    let firmware_version = decode_firmware(&body[6..11], &body[11..16]);

    let eq_gains: Vec<i8> = body[34..42]
        .iter()
        .map(|&b| ((b as i16) - EQ_OFFSET).clamp(EQ_MIN_GAIN as i16, EQ_MAX_GAIN as i16) as i8)
        .collect();

    let extract_action = |pair_idx: usize| -> TouchAction {
        let raw = body[55 + pair_idx * 2 + 1];
        let nibble = if tws_connected { raw & 0x0F } else { raw >> 4 };
        TouchAction::from_nibble(nibble)
    };

    let touch_mappings = TouchConfig {
        left_single_tap: extract_action(0),
        right_single_tap: extract_action(1),
        left_double_tap: extract_action(2),
        right_double_tap: extract_action(3),
        left_hold: extract_action(4),
        right_hold: extract_action(5),
    };

    let is_gaming_mode = body[71] != 0;
    let prompt_tones = body[72] != 0;

    Some(R50iState {
        left_battery,
        right_battery,
        is_gaming_mode,
        prompt_tones,
        firmware_version,
        eq_gains,
        touch_mappings,
    })
}

/// Builds the `0x01 0x01` state-request packet (`08 ee 00 00 00 01 01 0a 00 02`).
#[uniffi::export]
pub fn build_request_state_packet() -> Vec<u8> {
    encode_frame(CMD_REQUEST_STATE, &[])
}

/// Builds the `0x02 0x83` EQ+DRC packet for factory presets or a custom 8-band curve (`-60..=60`).
#[uniffi::export]
pub fn build_eq_packet(gains: Vec<i8>) -> Vec<u8> {
    let mut visible = [0i8; 8];
    for (i, dst) in visible.iter_mut().enumerate() {
        *dst = gains
            .get(i)
            .copied()
            .unwrap_or(0)
            .clamp(EQ_MIN_GAIN, EQ_MAX_GAIN);
    }

    let matched_preset = FACTORY_PRESETS
        .iter()
        .find(|(_, preset_gains)| *preset_gains == visible)
        .map(|(id, _)| *id);

    let (preset_id, band9, band10) = match matched_preset {
        Some(id) => (id, 0i16, -120i16),
        None => (EQ_CUSTOM_PRESET_ID, 0i16, 0i16),
    };

    let mut bands_10 = [0i16; 10];
    for i in 0..8 {
        bands_10[i] = visible[i] as i16;
    }
    bands_10[8] = band9;
    bands_10[9] = band10;

    let drc_10 = apply_drc(&bands_10);

    let mut body = Vec::with_capacity(22);
    body.extend_from_slice(&preset_id.to_le_bytes());
    for &g in &bands_10 {
        body.push(encode_eq_byte(g));
    }
    for &g in &drc_10 {
        body.push(encode_eq_byte(g));
    }

    encode_frame(CMD_SET_EQ_DRC, &body)
}

/// Builds the `0x01 0x87` gaming (low-latency) mode toggle packet.
#[uniffi::export]
pub fn build_gaming_mode_packet(enabled: bool) -> Vec<u8> {
    encode_frame(CMD_SET_GAMING_MODE, &[u8::from(enabled)])
}

/// Builds the `0x01 0x83` prompt tones (touch tone) toggle packet.
#[uniffi::export]
pub fn build_prompt_tones_packet(enabled: bool) -> Vec<u8> {
    encode_frame(CMD_SET_TOUCH_TONE, &[u8::from(enabled)])
}

/// Builds a single `0x04 0x81` touch button remap frame.
/// `gesture_id`: `2` = single tap, `0` = double tap, `1` = 2s hold.
#[uniffi::export]
pub fn build_touch_button_packet(left: bool, gesture_id: u8, action: TouchAction) -> Vec<u8> {
    let side = if left { 0x00 } else { 0x01 };
    encode_frame(CMD_SET_BUTTON, &[side, gesture_id, action.to_tws_byte()])
}

/// Builds the sequence of `0x04 0x81` frames encoding all six touch mappings in `TouchConfig`.
#[uniffi::export]
pub fn build_touch_remap_packet(config: TouchConfig) -> Vec<u8> {
    let entries = [
        (0x00u8, 0x02u8, config.left_single_tap),
        (0x01, 0x02, config.right_single_tap),
        (0x00, 0x00, config.left_double_tap),
        (0x01, 0x00, config.right_double_tap),
        (0x00, 0x01, config.left_hold),
        (0x01, 0x01, config.right_hold),
    ];

    let mut out = Vec::with_capacity(entries.len() * (FRAME_OVERHEAD + 3));
    for (side, button_id, action) in entries {
        out.extend_from_slice(&encode_frame(
            CMD_SET_BUTTON,
            &[side, button_id, action.to_tws_byte()],
        ));
    }
    out
}

/// Builds the `0x10 0x89` Find Earbuds packet (`[left_ring, right_ring, case_ring]`).
#[uniffi::export]
pub fn build_find_earbud_packet(left: bool, ring: bool) -> Vec<u8> {
    let left_byte = u8::from(left && ring);
    let right_byte = u8::from(!left && ring);
    encode_frame(CMD_FIND_EARBUD, &[left_byte, right_byte, 0x00])
}

#[cfg(test)]
mod tests {
    use super::*;

    fn wrap_inbound(cmd: [u8; 2], body: &[u8]) -> Vec<u8> {
        let len = FRAME_OVERHEAD + body.len();
        let mut out = Vec::with_capacity(len);
        out.extend_from_slice(&INBOUND_HEADER);
        out.extend_from_slice(&cmd);
        out.extend_from_slice(&(len as u16).to_le_bytes());
        out.extend_from_slice(body);
        out.push(checksum(&out));
        out
    }

    #[test]
    fn request_state_packet_matches_openscq30_vector() {
        assert_eq!(
            build_request_state_packet(),
            vec![0x08, 0xee, 0x00, 0x00, 0x00, 0x01, 0x01, 0x0a, 0x00, 0x02]
        );
    }

    #[test]
    fn parses_real_r50i_state_packet() {
        // Recorded R50i packet body from OpenSCQ30 a3949::tests::r50i_matches_soundcore_app
        let body: Vec<u8> = vec![
            0, 1, 3, 3, 0, 0, 49, 57, 46, 52, 51, 49, 57, 46, 52, 51, 51, 57, 52, 57, 51, 70, 50,
            52, 57, 69, 50, 68, 66, 54, 70, 52, 0, 0, 120, 120, 120, 120, 120, 120, 120, 120, 120,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 14, 1, 246, 1, 246, 1, 98, 1, 99, 1, 51, 1, 51, 255,
            255, 255, 49, 0, 0, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255,
            255, 255,
        ];
        let frame = wrap_inbound([0x01, 0x01], &body);
        let state = parse_incoming_packet(frame).expect("valid R50i state packet");

        assert_eq!(state.left_battery, 60);
        assert_eq!(state.right_battery, 60);
        assert_eq!(state.firmware_version, "19.43");
        assert!(!state.is_gaming_mode);
        assert!(!state.prompt_tones);
        assert_eq!(state.eq_gains, vec![0, 0, 0, 0, 0, 0, 0, 0]);
        assert_eq!(
            state.touch_mappings,
            TouchConfig {
                left_single_tap: TouchAction::PlayPause,
                right_single_tap: TouchAction::PlayPause,
                left_double_tap: TouchAction::PreviousTrack,
                right_double_tap: TouchAction::NextTrack,
                left_hold: TouchAction::NextTrack,
                right_hold: TouchAction::NextTrack,
            }
        );
    }

    #[test]
    fn parses_single_bud_disconnected_state() {
        // Recorded P20i/A3949 single-bud packet from OpenSCQ30
        let body: Vec<u8> = vec![
            1, 0, 255, 4, 0, 0, 0, 0, 0, 0, 0, 49, 52, 46, 52, 51, 51, 57, 52, 57, 66, 57, 65, 69,
            67, 55, 50, 67, 57, 67, 49, 56, 0, 0, 120, 120, 120, 120, 120, 120, 120, 120, 120, 0,
            0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 14, 1, 255, 1, 255, 1, 245, 1, 102, 1, 242, 1, 51, 255,
            255, 255, 97, 0, 1, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255, 255,
            255, 255,
        ];
        let state = parse_incoming_packet(wrap_inbound([0x01, 0x01], &body)).unwrap();
        assert_eq!(state.left_battery, 255);
        assert_eq!(state.right_battery, 80);
        assert_eq!(state.firmware_version, "14.43");
        assert!(state.prompt_tones);
        assert_eq!(state.touch_mappings.right_single_tap, TouchAction::None);
        assert_eq!(state.touch_mappings.right_double_tap, TouchAction::PlayPause);
        assert_eq!(state.touch_mappings.right_hold, TouchAction::NextTrack);
    }

    #[test]
    fn rejects_corrupted_checksum_and_short_packets() {
        let mut frame = wrap_inbound([0x01, 0x01], &[0u8; 75]);
        *frame.last_mut().unwrap() ^= 0xFF;
        assert!(parse_incoming_packet(frame).is_none());
        assert!(parse_incoming_packet(vec![0x09, 0xff, 0x00]).is_none());
    }

    #[test]
    fn drc_matches_openscq30_test_vector() {
        // Exact vector from OpenSCQ30 set_equalizer_with_drc::tests::it_matches_a_manually_crafted_packet
        let drc_exact = apply_drc(&[-60, 60, 23, 120, 22, -120, -4, 16, 0, -120]);
        assert_eq!(drc_exact, [-11, 14, -8, 16, 3, -18, 6, 1, 0, -120]);

        let eq_packet = build_eq_packet(vec![0, 0, 0, 0, 0, 0, 0, 0]);
        assert_eq!(&eq_packet[..7], &[0x08, 0xee, 0x00, 0x00, 0x00, 0x02, 0x83]);
        assert_eq!(eq_packet.len(), 32);
        // Soundcore Signature preset ID = 0x0000
        assert_eq!(&eq_packet[9..11], &[0x00, 0x00]);
        // Custom curve uses 0xFEFE preset ID and [0, 0] invisible bands
        let custom = build_eq_packet(vec![10, -20, 30, 0, -10, 25, 15, -5]);
        assert_eq!(&custom[9..11], &[0xfe, 0xfe]);
        assert_eq!(&custom[19..21], &[120, 120]);
    }

    #[test]
    fn builds_control_packets_with_valid_checksum() {
        let gm = build_gaming_mode_packet(true);
        assert_eq!(gm, vec![0x08, 0xee, 0x00, 0x00, 0x00, 0x01, 0x87, 0x0b, 0x00, 0x01, 0x8a]);

        let pt = build_prompt_tones_packet(false);
        assert_eq!(pt, vec![0x08, 0xee, 0x00, 0x00, 0x00, 0x01, 0x83, 0x0b, 0x00, 0x00, 0x85]);

        let find_l = build_find_earbud_packet(true, true);
        assert_eq!(find_l, vec![0x08, 0xee, 0x00, 0x00, 0x00, 0x10, 0x89, 0x0d, 0x00, 0x01, 0x00, 0x00, 0x9d]);

        let touch = build_touch_remap_packet(TouchConfig {
            left_single_tap: TouchAction::VolumeUp,
            right_single_tap: TouchAction::VolumeDown,
            left_double_tap: TouchAction::PreviousTrack,
            right_double_tap: TouchAction::NextTrack,
            left_hold: TouchAction::VoiceAssistant,
            right_hold: TouchAction::PlayPause,
        });
        assert_eq!(touch.len(), 6 * 13);
        assert_eq!(&touch[..13], &[0x08, 0xee, 0x00, 0x00, 0x00, 0x04, 0x81, 0x0d, 0x00, 0x00, 0x02, 0x00, 0x8a]);
    }
}
