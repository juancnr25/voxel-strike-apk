# Suma la carpeta "salida" de este trabajo a la rama de capturas
for n in 1 2 3 4 5; do
  rm -rf /tmp/caps; git clone -q --depth 1 -b yt-v4-capturas "https://x-access-token:$GT@github.com/$RP" /tmp/caps || exit 1
  cd /tmp/caps; rm -rf "$1"; cp -r "$OLDPWD/salida" "$1"; git add -A
  git -c user.name=pruebas -c user.email=pruebas@users.noreply.github.com commit -qm "$1 $GITHUB_RUN_NUMBER" --allow-empty
  git push -q origin yt-v4-capturas && exit 0
  cd "$OLDPWD"; sleep $((RANDOM % 9 + 2))
done
exit 1
