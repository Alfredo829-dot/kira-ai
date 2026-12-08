A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"
$A shell settings put secure enabled_accessibility_services '""'; sleep 1
$A shell settings put secure enabled_accessibility_services com.kiraai.app/com.kiraai.app.HandsService; $A shell settings put secure accessibility_enabled 1; sleep 3
$A shell dumpsys accessibility | grep -E "Bound services" | cut -c1-60
