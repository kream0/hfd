#!/bin/bash
# What each job of smoke.yml does on its emulator ($KIND). Everything runs; it fails if any part did.
bad=0
tour() { python3 tools/smoke/tour.py "$@" || bad=1; }
case $KIND in
  upgrade)
    tour dist/released.apk smoke-out upgrade upgrade dist/upgrade.apk ;;
  bits32)
    tour dist/bits32.apk smoke-out bits32 ;;
  *)
    tour "dist/$KIND.apk" smoke-out "$KIND"
    # Its starts once more, twice (runners differ too much to compare two jobs').
    python3 tools/smoke/tour.py "dist/$KIND.apk" smoke-out "$KIND" starts
    python3 tools/smoke/tour.py "dist/$KIND.apk" smoke-out "$KIND" starts
    if [ "$KIND" = r8 ]; then tour dist/r8-old.apk smoke-out r8-old update; fi ;;
esac
exit $bad
