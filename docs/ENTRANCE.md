# Entrance panel (Shelly Wall Display XL)

`custom:church-entrance-card` draws the whole Entrance screen (800x1280, portrait) natively:
header (clock, weather, house headline), alarm card with arm/disarm sheet and keypad, doorbell
camera, front door tile, light bar sliders (steps of 5 %), task counts, a PIN sheet, a
notifications sheet and the four footer buttons. It renders in the floating layer, like
`custom:fab-card`, so the view only needs the card in any section.

The four hardware keys (single press) trigger the four footer buttons. A ring or a hot alarm
(`pending`, `triggered`) minimises every sheet. Logic lives in `entrance/EntranceLogic.kt`
(unit tested in `EntranceLogicTest`).

```yaml
type: custom:church-entrance-card
alarm: alarm_control_panel.church_drive_alarm
camera: camera.front_door_live_view
driveway_camera: camera.driveway_live_view
ding: binary_sensor.front_door_ding      # on while the doorbell rings
door_contact: binary_sensor.front_door   # on = open
weather: weather.forecast_home
lights: [{entity: light.entrance, name: Entrance}]
todos: [{entity: todo.cleaning, name: Cleaning, color: "#5991F2"}]
# optional
lock_entity: lock.front_door             # unlock state follows it
pin_entity: input_text.house_pin         # compared on the panel
unlock_action / lock_action / clive_action / notifications_action / answer_action / hangup_action: <Lovelace action>
```

## House PIN (6 digits)

The PIN is never stored as plain text. The Clive Admin app writes a salted PBKDF2 hash to the
text helper named in `pin_hash_entity` (here `input_text.house_pin_hash`, mode password). The
panel checks what is typed against it on the panel (`EntrancePin.kt`), and locks the keypad for a
minute after 5 wrong codes. Format: `pbkdf2-sha256$<iterations>$<salt hex>$<hash hex>`.

```python
import hashlib, os
salt = os.urandom(16); n = 250_000
value = f"pbkdf2-sha256${n}${salt.hex()}${hashlib.pbkdf2_hmac('sha256', b'123456', salt, n).hex()}"
# set input_text.house_pin_hash to `value`
```

A 6-digit PIN has only a million values, so a hash cannot make it strong against someone who can
read the helper. Keep the helper visible to admins only.

## More config

`clive` (Assist satellite entity), `clive_agent`, `clive_pills` (`[{text, card: weather|doors}]`),
`clive_switches`, `night_entity`, `night_max_brightness`, `driveway_motion`, `mic_action`, `speaker_action`, `test_audio_action`,
`pairing_code_entity`, `reset_action`, `alarm_code_length`, `name`, `room`.

## Lights and night mode

Each light is a card laid out like the main app's collapsed light cards: the brightness bar (steps
of 5 %) with a power button, a presence pill (drains while the light counts down: "Someone's in",
"Off in 12 s", "Nobody in"). The 24-hour brightness histogram is
not used on this panel.

The slider, presence pill, wording and countdown are the Church Drive apps' own code, from the `:uikit`
module: a verbatim copy of `companion/android/uikit` in church-drive-cards (the real app files plus the
app's dark theme and Instrument Sans), drawn inside the app's own `cliveDarkScheme`. Never edit
`uikit/src` here: change the original and run `scripts/sync-uikit.sh <path to church-drive-cards>`. The data
comes from the church_drive integration's `church_drive/presence` websocket command. Without that
integration the card falls back to the `motion:` sensor set on the light ("Motion detected" / "No motion").

Night mode is a switch (`night_entity`, here `input_boolean.night_mode`; a routine can turn it on
and off). While it is on: the screen is dimmed, lights cannot be turned above `night_max_brightness`
(default 30 %), the task cards are hidden, and the notifications sheet lists only urgent things
(the alarm going off, the front door open). The doorbell, the alarm and Clive still work.

## First-run setup

On the first start the panel opens a short setup flow by itself: welcome, pairing code (when
`pairing_code_entity` or `clive` is set), whether the house PIN is set (when `pin_hash_entity` is
set; the PIN itself is set in the Clive Admin app), a microphone and speaker test (when
`test_audio_action` is set), done. Steps the config can't support are left out. Finishing or
skipping is remembered (`entrance_setup_done` in the dashboard prefs) and it never reopens by
itself; Settings, Panel has "Run setup again".

## Clive suggestions

The default pills are weather, doors, house safety, air quality, "anything need attention", all
lights off and good night. They only send the text to the conversation agent, so the last four
rely on the agent knowing the Church Drive scripts (`script.clive_home_safety_check`,
`clive_air_quality`, `clive_devices_attention`, `clive_doors`). Set `clive_pills` to change them.

## Settings

Full screen, a menu of pages. Display, Sound and Clive, Dashboard, Hardware, Connection and This
panel read and write PanelElevate's own settings through its local HTTP API (`/settings`). `scripts/setup.sh` stores the API token for it
(dashboard setting `panel_api_token`). Dashboard, Hardware and Connection
ask for the house PIN once per visit.

## Not verified

None of this has been compiled or run (no Android SDK here). Clive speaks only through the
satellite; the suggestion pills send text to `conversation.process` and show only structured
cards, never his words. Pairing shows a code and status; the pairing protocol itself lives in the
Clive Admin app. The Church Drive icon set is not used (MDI is).
