# IOS-07A, step 2 · The playback rules

Replace one file: `ios/RecallRules/Sources/RecallRules/Playback.swift`. Return it as a complete FILE block. No imports. Keep every public name and comment.

- `positionToSave`: 0 when `ended`, or when the length is known (not nil and above 0) and the position is within the last 5 seconds (`positionMs >= duration - 5000`). Otherwise the position, never below 0.
- `start`: the saved position, never below 0. 0 when the length is known and the saved position is at or past it.
- `seek`: never below 0. Never past the length when it is known.
- `AudioFileType.mime(of:)`: look only at the first 12 bytes and never read past the end.
  "ID3" → `audio/mpeg`. Bytes 4–7 "ftyp" → `audio/mp4`. "RIFF" with "WAVE" at bytes 8–11 → `audio/wav`. "fLaC" → `audio/flac`.
  First byte 0xFF and the top three bits of the second all set (`& 0xE0 == 0xE0`): if the two layer bits (`& 0x06`) are 0 it is ADTS AAC → `audio/aac`, otherwise `audio/mpeg`. For AAC the top four bits must be set (`& 0xF0 == 0xF0`), otherwise nil.
  Anything else → nil.
