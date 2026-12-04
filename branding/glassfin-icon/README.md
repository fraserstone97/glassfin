# Glassfin icon

The launcher icon and TV banner: the Jellyfin mark drawn as glass (light from the top left, a
specular rim, depth at the bottom, a soft coloured glow) on deep navy, in the spirit of Wholphin's
glossy cube. No text.

The Jellyfin mark (`jellyfin-icon-transparent.svg`) is the Jellyfin project's, by the Jellyfin
contributors, licensed [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/), from
[jellyfin-ux](https://github.com/jellyfin/jellyfin-ux). Glassfin's icon adapts it and is shared
under the same licence.

To regenerate (needs Python 3, Google Chrome and ImageMagick):

```bash
python3 mark.py out
zsh gen_res.sh "$PWD/out" ../../app/src/main/res
```

`mark.py` writes `fg.svg` and `bg.svg` (the adaptive icon's layers, 108 dp), `icon.svg` (both
together) and `banner.svg` (the 320 x 180 dp TV banner). `gen_res.sh` renders them at twice
the size in headless Chrome and scales them down for every density. The monochrome layer for
themed icons is the vector `app/src/main/res/drawable/ic_launcher_glassfin_mono.xml`.
