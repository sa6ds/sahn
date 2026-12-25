#!/bin/sh
# Puts the website together in dist/: the site itself, and a working copy of Sahn at /try/
set -e
cd "$(dirname "$0")/.."
URL="https://${VERCEL_PROJECT_PRODUCTION_URL:-localhost:4120}"
rm -rf dist; mkdir -p dist/try
cp -R site/img site/manifest.webmanifest dist/
sed "s#SITE_URL#$URL#g" site/index.html > dist/index.html
sed 's#<title>Sahn</title>#<title>Sahn</title><meta name="description" content="Sahn, running in your browser."><link rel="icon" href="/img/icon.svg" type="image/svg+xml"><link rel="apple-touch-icon" href="/img/icon-180.png"><link rel="manifest" href="/manifest.webmanifest">#' index.html > dist/try/index.html
for f in settings live find film; do echo '{}' > dist/try/$f.json; done
for f in theaters onnow; do echo '[]' > dist/try/$f.json; done
