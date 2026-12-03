#!/usr/bin/env python3
"""Prepare an experimental combined Gradle project in a disposable directory."""
import shutil
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

source = Path(__file__).resolve().parents[1]
host = Path(sys.argv[1]).resolve()
module = host / "mosaico"
if module.exists() or not (host / "smarttubetv/build.gradle").is_file():
    raise SystemExit("Indique uma cópia limpa do projeto SmartTube com seus submódulos.")

module.mkdir()
shutil.copytree(source / "app/src", module / "src")
if (source / "app/.ffmpeg").is_dir():
    shutil.copytree(source / "app/.ffmpeg", module / ".ffmpeg")
shutil.copy2(source / "app/lint.xml", module / "lint.xml")
build = (source / "app/build.gradle").read_text()
build = build.replace("com.android.application", "com.android.library")
build = build.replace("    packaging { jniLibs { useLegacyPackaging = true } }\n", "")
build = build.replace("    defaultConfig {", "    defaultConfig {\n        missingDimensionStrategy \"default\", \"stbeta\"")
build = build.replace("        applicationId 'br.com.mosaicotv'\n", "")
build = build.replace("        targetSdk 34\n", "")
build = build.replace("        versionCode 70\n        versionName '2.2.0-beta29'\n",
                      "        buildConfigField 'int', 'VERSION_CODE', '71'\n"
                      "        buildConfigField 'String', 'VERSION_NAME', '\"2.2.0-beta30\"'\n")
build = build.replace("        java.srcDir '../.sabr/SmartTube/common/src/main/java'\n", "")
build = build.replace("        assets.srcDir '../.sabr/licenses'\n", "")
for old, new in {
    "sabr-core": "exoplayer-library-core",
    "sabr-source": "exoplayer-library-sabr",
    "sabr-api": "youtubeapi",
    "sabr-utils": "sharedutils",
}.items():
    build = build.replace(f"project(':{old}')", f"project(':{new}')")
build = build.replace("    implementation project(':youtubeapi')",
                      "    implementation project(':youtubeapi')\n"
                      "    implementation project(':mediaserviceinterfaces')\n"
                      "    implementation project(':common')")
(module / "build.gradle").write_text(build)

with (host / "settings.gradle").open("a") as settings:
    settings.write("\ninclude ':mosaico'\n")

root_build = host / "build.gradle"
configuration = root_build.read_text()
root_build.write_text(configuration.replace(
    "classpath 'com.android.tools.build:gradle:7.4.2'",
    "classpath 'com.android.tools.build:gradle:7.4.2'\n"
    "        classpath 'com.android.tools:r8:8.6.27'",
    1))

host_build = host / "smarttubetv/build.gradle"
build = host_build.read_text()
build = re.sub(r"^.*apply plugin: .*com\.google\.(?:gms\.google-services|firebase\.crashlytics).*\n", "", build, flags=re.MULTILINE)
build = build.replace("compileSdkVersion project.properties.compileSdkVersion", "compileSdkVersion 35")
build = build.replace("minSdkVersion project.properties.minSdkVersion", "minSdkVersion 24")
build = build.replace("targetSdkVersion project.properties.targetSdkVersion", "targetSdkVersion 34")
build = build.replace('ndkVersion "21.0.6113669"', 'ndkVersion "27.2.12479018"')
build = re.sub(r'applicationId "[^"]+"', 'applicationId "br.com.mosaicotv"', build)
build = re.sub(r'versionCode \d+', 'versionCode 71', build, count=1)
build = re.sub(r'versionName "[^"]+"', 'versionName "2.2.0-beta30"', build, count=1)
build += "\ndependencies { implementation project(':mosaico') }\n"
host_build.write_text(build)

android_uri = "http://schemas.android.com/apk/res/android"
android = f"{{{android_uri}}}"
ET.register_namespace("android", android_uri)
host_manifest = host / "smarttubetv/src/main/AndroidManifest.xml"
tree = ET.parse(host_manifest)
application = tree.getroot().find("application")
application.set(android + "label", "Mosaico TV")
tools_replace = "{http://schemas.android.com/tools}replace"
ET.register_namespace("tools", "http://schemas.android.com/tools")
application.set(tools_replace, ",".join(filter(None, [application.get(tools_replace), "android:label"])))
for activity in application.findall("activity") + application.findall("activity-alias"):
    for intent_filter in activity.findall("intent-filter"):
        if any(action.get(android + "name") == "android.intent.action.MAIN"
               for action in intent_filter.findall("action")):
            activity.remove(intent_filter)
tree.write(host_manifest, encoding="unicode")

manifest = module / "src/main/AndroidManifest.xml"
tree = ET.parse(manifest)
tree.getroot().set("package", "br.com.mosaicotv")
application = tree.getroot().find("application")
for name in ("label", "theme", "banner", "icon", "usesCleartextTraffic", "allowBackup"):
    application.attrib.pop(android + name, None)
for provider in application.findall("provider"):
    if provider.get(android + "name") == "androidx.core.content.FileProvider":
        provider.set(android + "name", "br.com.mosaicotv.MosaicoUpdateProvider")
for activity in application.findall("activity"):
    name = activity.get(android + "name")
    if name == ".YoutubeActivity":
        application.remove(activity)
    else:
        activity.set(android + "name", "br.com.mosaicotv" + name)
        activity.set(android + "theme", "@style/AppTheme")
tree.write(manifest, encoding="unicode")

java = module / "src/main/java/br/com/mosaicotv"
(java / "MosaicoUpdateProvider.java").write_text(
    "package br.com.mosaicotv;\n\n"
    "public final class MosaicoUpdateProvider extends androidx.core.content.FileProvider {}\n")
(java / "YoutubeActivity.java").unlink()
activity = java / "MainActivity.java"
activity.write_text(activity.read_text().replace(
    "new Intent(this, YoutubeActivity.class)",
    'new Intent().setClassName(this, '
    '"com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity")'))
