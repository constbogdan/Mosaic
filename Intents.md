# Intents

> [!IMPORTANT]
> This feature is experimental and the exact behaviors and/or parameters may change at any time

Mosaic accepts [intents](https://developer.android.com/guide/components/intents-filters) to load or play specified media.

Parameters can be specified as "extras" (eg `--es query value`) or as query parameters to the data URI (eg `-d mosaic://search?query=value`).
For `mosaic://` URIs, the URI host selects the action even when Android supplies `ACTION_VIEW`; unrelated URI hosts do not override the explicit action.

UUID parameters can be specified with or without hyphens.

The installed production package is `io.github.constbogdan.mosaic`; Debug appends `.debug`.
The activity retains the upstream-derived class name `com.github.damontecres.wholphin.MainActivity`.
These are different identities: use the installed package before `/` and the full activity class
after it. The manifest registers `${applicationId}.PLAYBACK`, so production uses
`io.github.constbogdan.mosaic.PLAYBACK` and Debug uses `io.github.constbogdan.mosaic.debug.PLAYBACK`.
The intent service also recognizes the legacy `com.github.damontecres.wholphin.PLAYBACK` action;
its availability for implicit resolution is not established by that service check alone.

If using data URI query parameters on the command line, you need to escape ampersands: `itemId=...\&userId=...`

## Server/user switching

You can choose a server and user to switch to with the `serverId` and `userId` UUID parameters. If the profile is not protected, the app will switch to it.

If not specified, the app will use the current user if auto sign in is enabled.

## Search

Action: `android.intent.action.SEARCH`

Shorthand action: `search`

Parameters:
- `query` - Optional, prepopulate the search field


### Examples

Full format
```bash
adb shell am start \
  -a android.intent.action.SEARCH \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es query "Avengers"
```

URI based
```bash
adb shell am start -d 'mosaic://search?query=Avengers'
```

Multi-word query:
```bash
# Whole shell command is wrapped in double quotes
adb shell "am start \
  -a android.intent.action.SEARCH \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es query 'Avengers Endgame'"

adb shell am start -d 'mosaic://search?query=Avengers+Endgame'
adb shell am start -d 'mosaic://search?query=Avengers%20Endgame'
```

## View

This opens the app to the specified item such as an episode or movie

Action: `android.intent.action.VIEW`

Shorthand action: `view`

Parameters:
- `itemId` - Optional, the UUID of the media item, if not set, goes to home screen


### Examples

Full format
```bash
adb shell am start \
  -a android.intent.action.VIEW \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d"
```

URI based
```bash
adb shell am start -d 'mosaic://view?itemId=5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d'
```

## Playback

Action: `io.github.constbogdan.mosaic.PLAYBACK` (production)

Shorthand action: `play`

Parameters:
- `itemId` - Required, the UUID of the media item
- `position` - Optional, the start position for playback in milliseconds
- `shuffle` - Optional, whether to shuffle the resulting items

### Examples

Full format
```bash
adb shell am start \
  -a io.github.constbogdan.mosaic.PLAYBACK \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d"
```

URI based
```bash
adb shell am start -d 'mosaic://play?itemId=5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d'
```

Start at 4m30s:
```bash
adb shell am start \
  -a io.github.constbogdan.mosaic.PLAYBACK \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d" \
  --el position 270000

adb shell am start -d 'mosaic://play?itemId=5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d\&position=270000'
```

Shuffle a series (`itemId` is the Series ID):
```bash
adb shell am start \
  -a io.github.constbogdan.mosaic.PLAYBACK \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d" \
  --ez shuffle true

adb shell am start -d 'mosaic://play?itemId=5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d\&shuffle=true'
```

## More examples

### Switch user

Full format
```bash
# Switch user, go to item
adb shell am start \
  -a android.intent.action.VIEW \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d" \
  --es serverId "341880f9-ca88-4038-8718-f6b2407950b1" \
  --es userId "5c8575e0-468d-44fb-8c70-00aa79160587"

# Switch user, go to home screen
adb shell am start \
  -a android.intent.action.VIEW \
  -n 'io.github.constbogdan.mosaic/com.github.damontecres.wholphin.MainActivity' \
  --es serverId "341880f9-ca88-4038-8718-f6b2407950b1" \
  --es userId "5c8575e0-468d-44fb-8c70-00aa79160587"
```

URI based
```bash
adb shell am start -d 'mosaic://view?itemId=66c80aaac9c17d3761782d2205520229\&serverId=341880f9-ca88-4038-8718-f6b2407950b1\&userId=5c8575e0-468d-44fb-8c70-00aa79160587'
```

### Debug build

Debug builds have a different package, so you must specify the component by its full name:

```bash
adb shell am start \
  -a android.intent.action.VIEW \
  -n 'io.github.constbogdan.mosaic.debug/com.github.damontecres.wholphin.MainActivity' \
  --es itemId "5cf8f8e7-2a5f-4aa9-8c12-ddf63d42ee6d"
```
