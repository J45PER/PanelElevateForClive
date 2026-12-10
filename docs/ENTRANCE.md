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

Not built yet: the Clive sheet, the multi-page Settings and the setup flow from the web
mockup, two-way audio controls on the camera, and the Church Drive icon set (MDI is used).
The Clive footer button runs `clive_action` until the sheet exists.
