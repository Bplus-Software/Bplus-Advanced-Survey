#!/bin/bash
# Screenshots of the real app on the emulator (Basem's Dec 12 approval: public
# test branch, temporary debug key, screenshots and logs only, no APK artifacts).
set -u
PKG=com.bplus.advancedsurvey
OUT=out
mkdir -p $OUT
shot() { adb shell screencap -p /sdcard/s.png; adb pull /sdcard/s.png "$OUT/$1.png" >/dev/null 2>&1; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/$1.xml" >/dev/null 2>&1; }
tap_text() {  # tap the first node whose text/desc matches any argument
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  local b
  b=$(python3 - "$@" <<'PY'
import sys, re, xml.etree.ElementTree as ET
want = [w.lower() for w in sys.argv[1:]]
try:
    t = ET.parse('/tmp/ui.xml')
except Exception:
    print(''); raise SystemExit
for n in t.iter('node'):
    txt = (n.get('text','') + ' ' + n.get('content-desc','')).strip().lower()
    if txt and any(w in txt for w in want):
        m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds',''))
        if m:
            a,b_,c,d = map(int, m.groups())
            print((a+c)//2, (b_+d)//2); raise SystemExit
print('')
PY
)
  if [ -n "$b" ]; then echo "tap '$*' at $b"; adb shell input tap $b; sleep 2; return 0; fi
  echo "no node for '$*'"; return 1
}

adb wait-for-device
adb shell input keyevent 82
adb install -r -g $OUT/app-debug.apk
adb shell pm list packages | grep advancedsurvey

echo "=== default locale, light ==="
launch() {
  adb shell am force-stop $PKG
  adb shell am start -W -n $PKG/com.bplus.surveynavigator.MainActivity 2>&1 | tail -4
  sleep 7
  adb shell dumpsys window 2>/dev/null | grep -m1 mCurrentFocus || true
}
launch
shot 01-main-default
dump 01-main-default

echo "=== arabic (per-app locale, API 33) ==="
adb shell cmd locale set-app-locales $PKG --locales ar-SA || true
launch
shot 02-main-arabic
dump 02-main-arabic

echo "=== bottom bar ==="
tap_bottom() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
  local b
  b=$(python3 - "$1" <<'PY2'
import sys, re, xml.etree.ElementTree as ET
which = int(sys.argv[1])
try: t = ET.parse('/tmp/ui.xml')
except Exception: print(''); raise SystemExit
h = 0
try: h = int(t.getroot().get('bounds','[0,0][0,0]').split('][')[1].split(',')[1].strip(']'))
except Exception: h = 640
cands = []
for n in t.iter('node'):
    m = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', n.get('bounds',''))
    if not m: continue
    a,b_,c,d = map(int, m.groups())
    if n.get('clickable') == 'true' and b_ > h*0.78:
        cands.append(((a+c)//2, (b_+d)//2, c-a))
cands.sort()
if len(cands) > which: print(cands[which][0], cands[which][1])
else: print('')
PY2
)
  if [ -n "$b" ]; then echo "tap bottom[$1] at $b"; adb shell input tap $b; sleep 2; return 0; fi
  echo "no bottom node $1"; return 1
}

echo "=== open the add menu / bottom bar cards ==="
tap_bottom 0 && shot 03-card-arabic && dump 03-card-arabic
for label in "إضافة" "نقطة جديدة" "Add point" "اضافه"; do
  if tap_text "$label"; then shot 03-card-arabic; dump 03-card-arabic; break; fi
done
adb shell input keyevent 4; sleep 1

echo "=== settings ==="
for label in "الإعدادات" "الاعدادات" "Settings"; do
  if tap_text "$label"; then sleep 2; shot 04-settings-arabic; dump 04-settings-arabic; break; fi
done

echo "=== dark mode ==="
adb shell cmd uimode night yes
sleep 2
launch
shot 05-main-dark
dump 05-main-dark
for label in "الإعدادات" "الاعدادات" "Settings"; do
  if tap_text "$label"; then sleep 2; shot 06-settings-dark; dump 06-settings-dark; break; fi
done
adb shell cmd uimode night no

echo "=== logcat tail ==="
adb logcat -d -t 400 > $OUT/logcat.txt || true
ls -la $OUT
