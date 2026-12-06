# Sourced by check-full and run-sim (POSIX sh): finds the simulator by name and makes sure it runs with a
# window. A simulator booted without a window crash-loops SpringBoard under iOS 27, and macOS reports every
# crash, so these scripts never boot one headless (REV-6 finding 37):
#   - a simulator of that name that is already booted is used as it is and left running;
#   - otherwise DeviceHub (Xcode 27; the Simulator app before it) is opened first, so the simulator gets its
#     window, and then the simulator is booted. `sim_stop_if_started` shuts down only what was started here
#     and quits DeviceHub only if it was not open before.
# Never erases or creates a simulator.

sim_udid=""
sim_started=0
sim_opened_hub=0

# The UDID of the available simulator named "$1"; a booted one of that name first.
sim_find() {
    list="$(xcrun simctl list devices available)"
    sim_udid="$(printf '%s\n' "$list" | grep -F "    $1 (" | grep -F "(Booted)" | head -n 1 | sed -E 's/.*\(([0-9A-F-]{36})\).*/\1/')"
    if [ -z "$sim_udid" ]; then
        sim_udid="$(printf '%s\n' "$list" | grep -F "    $1 (" | head -n 1 | sed -E 's/.*\(([0-9A-F-]{36})\).*/\1/')"
    fi
    if [ -z "$sim_udid" ]; then
        echo "No available simulator named \"$1\" (IOS_SIMULATOR picks another)." >&2
        return 1
    fi
}

# Makes sure the simulator named "$1" runs with a window; sets sim_udid.
sim_start() {
    sim_find "$1"
    if xcrun simctl list devices | grep -F "($sim_udid)" | grep -qF "(Booted)"; then
        return 0
    fi

    hub="/Applications/Xcode.app/Contents/Applications/DeviceHub.app"
    if [ -d "$hub" ]; then
        # DeviceHub does not boot a device it is given; it shows the window of a device booted while it is open.
        pgrep -x DeviceHub >/dev/null || sim_opened_hub=1
        open -a DeviceHub
        tries=0
        until pgrep -x DeviceHub >/dev/null; do
            tries=$((tries + 1))
            [ "$tries" -gt 30 ] && { echo "DeviceHub did not start." >&2; return 1; }
            sleep 1
        done
        sim_started=1
        if ! xcrun simctl boot "$sim_udid"; then
            # A boot that fails (for example "system shell crashed") must not stay half up.
            xcrun simctl shutdown "$sim_udid" 2>/dev/null || true
            return 1
        fi
    else
        # Before Xcode 27: the Simulator app boots the device it is given, with its window.
        sim_started=1
        open -a Simulator --args -CurrentDeviceUDID "$sim_udid"
    fi
    xcrun simctl bootstatus "$sim_udid" >/dev/null
}

# Shuts down the simulator and quits DeviceHub, each only if this script started it.
sim_stop_if_started() {
    if [ "$sim_started" -eq 1 ] && [ -n "$sim_udid" ]; then
        xcrun simctl shutdown "$sim_udid" 2>/dev/null || true
        sim_started=0
    fi
    if [ "$sim_opened_hub" -eq 1 ]; then
        osascript -e 'quit app "DeviceHub"' >/dev/null 2>&1 || true
        sim_opened_hub=0
    fi
}
