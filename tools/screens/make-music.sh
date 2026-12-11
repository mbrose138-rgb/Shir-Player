#!/bin/bash
# Makes made-up sample songs (quiet tones) with titles, artists, albums and cover art.
set -e
out=$1; mkdir -p "$out"
i=0
while IFS='|' read -r artist album c0 c1 tracks; do
  i=$((i+1))
  d="$out/$artist/$album"; mkdir -p "$d"
  ffmpeg -nostdin -loglevel error -y -f lavfi -i "gradients=s=600x600:c0=$c0:c1=$c1:n=2:type=linear:x0=0:y0=0:x1=600:y1=600" -frames:v 1 "$d/cover.jpg" \
    || ffmpeg -nostdin -loglevel error -y -f lavfi -i "color=c=$c0:s=600x600" -frames:v 1 "$d/cover.jpg"
  n=0
  IFS=',' read -ra T <<< "$tracks"
  for t in "${T[@]}"; do
    n=$((n+1)); dur=$((150 + (i*37 + n*53) % 160))
    ffmpeg -nostdin -loglevel error -y -f lavfi -i "sine=f=$((180+n*40)):d=$dur" -i "$d/cover.jpg" -map 0 -map 1 \
      -c:a libmp3lame -b:a 32k -ac 1 -c:v mjpeg -id3v2_version 3 \
      -metadata title="$t" -metadata artist="$artist" -metadata album_artist="$artist" -metadata album="$album" \
      -metadata track="$n" -metadata genre="$( [ $((i%2)) = 0 ] && echo Pop || echo Acoustic )" -metadata date="202$((i%6))" \
      -metadata:s:v comment="Cover (front)" "$d/$(printf %02d $n) $t.mp3"
  done
done <<'LIST'
Lena Marlow|Paper Lanterns|#F4A261|#9B2226|Paper Lanterns,Slow Morning,Harbour Lights,Northern Line,Kite Season
The Night Orchards|Low Tide|#0B3954|#7B5CFF|Low Tide,Saltwater,Blue Hour,Moonrise
Avi Stern|Kol Echad|#2A9D8F|#264653|Kol Echad,Yerushalayim Rain,Eleven Steps,Home Again
Northbound|Glass Cities|#E76F51|#3D0C62|Glass Cities,Signal,Overpass,Neon Rain,Last Train
Miriam Dahan|Morning Light|#FFD166|#EF476F|Morning Light,Candles,Open Window,Sunday Bread
Echo Valley|Open Roads|#06D6A0|#118AB2|Open Roads,Fields,Long Way Round,Dust and Gold
Ben Asher|Quiet Hours|#B5838D|#6D6875|Quiet Hours,Lamplight,Paper Boats
Cedar & Stone|Bright Fields|#90BE6D|#277DA1|Bright Fields,Orchard Song,Lantern,Wild Thyme
LIST
find "$out" -name '*.mp3' | wc -l
