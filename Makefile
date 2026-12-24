# Android Studio's SDK is reused; override ANDROID_HOME for another location.
ANDROID_HOME ?= $(if $(ANDROID_SDK_ROOT),$(ANDROID_SDK_ROOT),$(HOME)/Android/Sdk)
ADB := $(ANDROID_HOME)/platform-tools/adb
ORCA ?= orca-ide
AVD ?= Pixel_10
APK := app/build/outputs/apk/debug/app-debug.apk

.DEFAULT_GOAL := help
.PHONY: help test lint build emulator devices install run android-test logcat

help:
	@printf '%s\n' \
	  'make test          Unit tests on the host (no emulator)' \
	  'make lint          Android Lint' \
	  'make build         Compile and package the debug APK' \
	  'make emulator      Boot/attach Pixel_10 in Orca (override AVD=...)' \
	  'make devices       List adb devices and serials' \
	  'make install       Build and install debug APK, preserving app data' \
	  'make run           Build, install, and open FinNote' \
	  'make android-test  Instrumentation tests on connected devices' \
	  'make logcat        Stream Android runtime errors (Ctrl+C to stop)' \
	  '' \
	  'Select one install/run/logcat target with ANDROID_SERIAL=emulator-5554.' \
	  'Override SDK: ANDROID_HOME=/path/to/sdk; Orca CLI: ORCA=orca.'

test:
	./gradlew :app:testDebugUnitTest --console=plain

lint:
	./gradlew :app:lintDebug --console=plain

build:
	./gradlew :app:assembleDebug --console=plain

emulator:
	$(ORCA) emulator attach "$(AVD)" --worktree active

devices:
	"$(ADB)" devices -l

install: build
	"$(ADB)" install -r "$(APK)"

run: install
	"$(ADB)" shell am start -W -n com.app.finnote/.SplashActivity

android-test:
	./gradlew :app:connectedDebugAndroidTest --console=plain

logcat:
	"$(ADB)" logcat AndroidRuntime:E '*:S'
