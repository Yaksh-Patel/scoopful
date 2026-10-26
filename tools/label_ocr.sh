#!/bin/zsh
# Reads evals/labels/*.jpg with the app's own text recognition on the connected device/AVD and writes
# the lines to app/src/test/resources/labels/<barcode>.json (chunk 29). Needs a debug build installed.
#     tools/label_ocr.sh
set -e
cd "$(dirname "$0")/.."
PKG=com.yaksh.thali
adb shell run-as $PKG rm -rf files/labels files/labels-ocr
adb shell run-as $PKG mkdir -p files/labels
for f in evals/labels/*.jpg; do
  adb push "$f" /data/local/tmp/label.jpg >/dev/null
  adb shell "cat /data/local/tmp/label.jpg | run-as $PKG sh -c 'cat > files/labels/$(basename $f)'"
done
adb shell rm -f /data/local/tmp/label.jpg
n=$(ls evals/labels/*.jpg | wc -l | tr -d ' ')
adb shell am start -n $PKG/.eval.LabelOcrActivity >/dev/null
until [ "$(adb shell run-as $PKG ls files/labels-ocr 2>/dev/null | grep -c json)" = "$n" ]; do sleep 2; done
mkdir -p app/src/test/resources/labels
for j in $(adb shell run-as $PKG ls files/labels-ocr); do
  adb exec-out run-as $PKG cat "files/labels-ocr/$j" > "app/src/test/resources/labels/$j"
done
echo "read $n photos -> app/src/test/resources/labels/"
