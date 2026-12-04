#!/bin/zsh
# gen_res.sh SVGDIR RESDIR — renders Glassfin's launcher icon layers, legacy icons and TV banner
# from fg.svg / bg.svg / icon.svg / banner.svg (made by mark.py) into Android res folders.
set -e
SRC=$1; RES=$2
CH="/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
T=$(mktemp -d)
shot() { "$CH" --headless=new --disable-gpu --hide-scrollbars --default-background-color=00000000 --force-device-scale-factor=2 --window-size=$2,$3 --screenshot=$T/$4 "file://$SRC/$1" >/dev/null 2>&1; }
shot fg.svg 432 432 fg.png
shot bg.svg 432 432 bg.png
shot icon.svg 432 432 icon.png
shot banner.svg 640 360 banner.png
typeset -A ADAPT=(mdpi 108 hdpi 162 xhdpi 216 xxhdpi 324 xxxhdpi 432)
typeset -A LEGACY=(mdpi 48 hdpi 72 xhdpi 96 xxhdpi 144 xxxhdpi 192)
typeset -A BANNER=(xhdpi 320x180 xxhdpi 480x270 xxxhdpi 640x360)
for d in ${(k)ADAPT}; do
  mkdir -p $RES/mipmap-$d
  magick $T/fg.png -filter Lanczos -resize ${ADAPT[$d]}x${ADAPT[$d]} -quality 100 -define webp:lossless=true $RES/mipmap-$d/ic_launcher_foreground.webp
  magick $T/bg.png -filter Lanczos -resize ${ADAPT[$d]}x${ADAPT[$d]} -quality 100 -define webp:lossless=true $RES/mipmap-$d/ic_launcher_background.webp
  # Legacy (pre-Android 8) icons: the full 108 dp art cropped to its middle 72 dp... as launchers did
  L=${LEGACY[$d]}
  magick $T/icon.png -gravity center -crop 70%x70%+0+0 +repage -filter Lanczos -resize ${L}x${L} -alpha set \
    \( -size ${L}x${L} xc:none -fill white -draw "roundrectangle 0,0 $((L-1)),$((L-1)) $((L*22/100)),$((L*22/100))" \) \
    -compose DstIn -composite -quality 100 -define webp:lossless=true $RES/mipmap-$d/ic_launcher.webp
  magick $T/icon.png -gravity center -crop 70%x70%+0+0 +repage -filter Lanczos -resize ${L}x${L} -alpha set \
    \( -size ${L}x${L} xc:none -fill white -draw "circle $((L/2)),$((L/2)) $((L/2)),0" \) \
    -compose DstIn -composite -quality 100 -define webp:lossless=true $RES/mipmap-$d/ic_launcher_round.webp
done
for d in ${(k)BANNER}; do
  mkdir -p $RES/mipmap-$d
  magick $T/banner.png -filter Lanczos -resize ${BANNER[$d]}! -strip $RES/mipmap-$d/ic_banner.png
done
rm -r $T
echo done
