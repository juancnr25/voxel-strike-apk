set -e
mkdir -p /tmp/sitio/d; cd /tmp/sitio
ffmpeg -v error -y -f lavfi -i testsrc2=size=1280x720:rate=30 -f lavfi -i sine=frequency=440 -t 40 -c:v libx264 -preset ultrafast -b:v 4M -c:a aac -pix_fmt yuv420p a.mp4
ffmpeg -v error -y -f lavfi -i testsrc=size=640x360:rate=25 -f lavfi -i sine=frequency=300 -t 30 -c:v libx264 -preset ultrafast -b:v 6M -c:a aac -pix_fmt yuv420p b.mp4
ffmpeg -v error -y -f lavfi -i mandelbrot=size=640x360 -frames:v 1 mini.jpg
ffmpeg -v error -y -i a.mp4 -map 0:v -map 0:v -map 0:v -map 0:a -c:v libx264 -preset ultrafast -c:a aac -b:v:0 3M -s:v:0 1280x720 -b:v:1 1.2M -s:v:1 854x480 -b:v:2 600k -s:v:2 640x360 -g 60 -seg_duration 4 -use_template 1 -use_timeline 0 -adaptation_sets "id=0,streams=v id=1,streams=a" -f dash d/pelicula.mpd
cp $1/v1.html $1/v2.html /tmp/sitio/
