#!/usr/bin/env python3
"""Erzeugt mobile/ios/SalonApp.xcodeproj/project.pbxproj aus den Dateien in SalonApp/.

Nötig, weil das Projekt unter Windows ohne Xcode angelegt wurde. Nach dem Hinzufügen
neuer Swift-Dateien erneut ausführen:  python mobile/ios/tools/generate_xcodeproj.py
(Alternativ: XcodeGen mit project.yml.)
"""
import hashlib
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "SalonApp")


def oid(name):
    return hashlib.md5(name.encode()).hexdigest()[:24].upper()


def q(s):
    return s if all(c.isalnum() or c in "._/" for c in s) else '"' + s.replace('"', '\\"') + '"'


swift, resources = [], []
groups = {}  # relativer Ordner -> [Kinder-IDs]
for dirpath, dirnames, filenames in os.walk(SRC):
    dirnames.sort()
    rel_dir = os.path.relpath(dirpath, SRC).replace("\\", "/")
    if rel_dir.endswith(".xcassets") or ".xcassets/" in rel_dir:
        continue
    groups.setdefault(rel_dir, [])
    for d in dirnames:
        child = (rel_dir + "/" + d).lstrip("./") if rel_dir != "." else d
        groups[rel_dir].append(("group", child))
    for f in sorted(filenames):
        rel = (rel_dir + "/" + f) if rel_dir != "." else f
        groups[rel_dir].append(("file", rel))
        if f.endswith(".swift"):
            swift.append(rel)
        elif f.endswith((".ttf", ".xcprivacy")):
            resources.append(rel)
    if dirpath.endswith(".xcassets"):
        pass
# Asset-Katalog als Ressource (Ordner, nicht durchlaufen)
for rel_dir, kids in list(groups.items()):
    for kind, child in list(kids):
        if kind == "group" and child.endswith(".xcassets"):
            kids.remove((kind, child))
            kids.append(("file", child))
            resources.append(child)
            groups.pop(child, None)

FILETYPES = {".swift": "sourcecode.swift", ".ttf": "file", ".plist": "text.plist.xml", ".entitlements": "text.plist.entitlements",
             ".xcassets": "folder.assetcatalog", ".xcprivacy": "text.xml"}

lines = []
w = lines.append
w("// !$*UTF8*$!\n{\n\tarchiveVersion = 1;\n\tclasses = {\n\t};\n\tobjectVersion = 56;\n\tobjects = {\n")

w("/* Begin PBXBuildFile section */\n")
for f in swift:
    w(f"\t\t{oid('build:' + f)} = {{isa = PBXBuildFile; fileRef = {oid('ref:' + f)}; }};\n")
for f in resources:
    w(f"\t\t{oid('build:' + f)} = {{isa = PBXBuildFile; fileRef = {oid('ref:' + f)}; }};\n")
w("/* End PBXBuildFile section */\n\n")

w("/* Begin PBXFileReference section */\n")
w(f"\t\t{oid('product')} = {{isa = PBXFileReference; explicitFileType = wrapper.application; includeInIndex = 0; path = SalonApp.app; sourceTree = BUILT_PRODUCTS_DIR; }};\n")
for rel_dir, kids in groups.items():
    for kind, child in kids:
        if kind != "file":
            continue
        name = os.path.basename(child)
        ext = os.path.splitext(name)[1]
        ftype = FILETYPES.get(ext, "file")
        w(f"\t\t{oid('ref:' + child)} = {{isa = PBXFileReference; lastKnownFileType = {ftype}; path = {q(name)}; sourceTree = \"<group>\"; }};\n")
w("/* End PBXFileReference section */\n\n")

w("/* Begin PBXFrameworksBuildPhase section */\n")
w(f"\t\t{oid('frameworks')} = {{isa = PBXFrameworksBuildPhase; buildActionMask = 2147483647; files = (\n\t\t\t); runOnlyForDeploymentPostprocessing = 0; }};\n")
w("/* End PBXFrameworksBuildPhase section */\n\n")

w("/* Begin PBXGroup section */\n")
w(f"\t\t{oid('maingroup')} = {{isa = PBXGroup; children = (\n\t\t\t\t{oid('group:.')},\n\t\t\t\t{oid('products')},\n\t\t\t); sourceTree = \"<group>\"; }};\n")
w(f"\t\t{oid('products')} = {{isa = PBXGroup; children = (\n\t\t\t\t{oid('product')},\n\t\t\t); name = Products; sourceTree = \"<group>\"; }};\n")
for rel_dir, kids in groups.items():
    children = "".join(f"\t\t\t\t{oid(('group:' if k == 'group' else 'ref:') + c)},\n" for k, c in kids)
    path = "SalonApp" if rel_dir == "." else os.path.basename(rel_dir)
    w(f"\t\t{oid('group:' + rel_dir)} = {{isa = PBXGroup; children = (\n{children}\t\t\t); path = {q(path)}; sourceTree = \"<group>\"; }};\n")
w("/* End PBXGroup section */\n\n")

T = oid("target")
w("/* Begin PBXNativeTarget section */\n")
w(f"\t\t{T} = {{isa = PBXNativeTarget; buildConfigurationList = {oid('targetconfigs')}; buildPhases = (\n"
  f"\t\t\t\t{oid('sources')},\n\t\t\t\t{oid('frameworks')},\n\t\t\t\t{oid('resources')},\n\t\t\t); buildRules = (\n\t\t\t); dependencies = (\n\t\t\t);"
  f" name = SalonApp; productName = SalonApp; productReference = {oid('product')}; productType = \"com.apple.product-type.application\"; }};\n")
w("/* End PBXNativeTarget section */\n\n")

w("/* Begin PBXProject section */\n")
w(f"\t\t{oid('project')} = {{isa = PBXProject; attributes = {{BuildIndependentTargetsInParallel = 1; LastSwiftUpdateCheck = 1600; LastUpgradeCheck = 1600; "
  f"TargetAttributes = {{ {T} = {{ CreatedOnToolsVersion = 16.0; }}; }}; }}; buildConfigurationList = {oid('projectconfigs')}; "
  f"compatibilityVersion = \"Xcode 14.0\"; developmentRegion = de; hasScannedForEncodings = 0; knownRegions = (\n\t\t\t\tde,\n\t\t\t\tBase,\n\t\t\t); "
  f"mainGroup = {oid('maingroup')}; productRefGroup = {oid('products')}; projectDirPath = \"\"; projectRoot = \"\"; targets = (\n\t\t\t\t{T},\n\t\t\t); }};\n")
w("/* End PBXProject section */\n\n")

w("/* Begin PBXResourcesBuildPhase section */\n")
res = "".join(f"\t\t\t\t{oid('build:' + f)},\n" for f in resources)
w(f"\t\t{oid('resources')} = {{isa = PBXResourcesBuildPhase; buildActionMask = 2147483647; files = (\n{res}\t\t\t); runOnlyForDeploymentPostprocessing = 0; }};\n")
w("/* End PBXResourcesBuildPhase section */\n\n")

w("/* Begin PBXSourcesBuildPhase section */\n")
src = "".join(f"\t\t\t\t{oid('build:' + f)},\n" for f in swift)
w(f"\t\t{oid('sources')} = {{isa = PBXSourcesBuildPhase; buildActionMask = 2147483647; files = (\n{src}\t\t\t); runOnlyForDeploymentPostprocessing = 0; }};\n")
w("/* End PBXSourcesBuildPhase section */\n\n")


def settings(d):
    return "".join(f"\t\t\t\t{k} = {v};\n" for k, v in d.items())


common = {
    "ALWAYS_SEARCH_USER_PATHS": "NO", "CLANG_ENABLE_MODULES": "YES", "ENABLE_STRICT_OBJC_MSGSEND": "YES",
    "IPHONEOS_DEPLOYMENT_TARGET": "16.0", "SDKROOT": "iphoneos", "SWIFT_VERSION": "5.0", "MARKETING_VERSION": "1.0.0",
    "CURRENT_PROJECT_VERSION": "1", "SA_API_BASE_URL": '"https://example.com/app-api.php"',
}
target = {
    "ASSETCATALOG_COMPILER_APPICON_NAME": "AppIcon", "ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME": "AccentColor",
    "CODE_SIGN_ENTITLEMENTS": "SalonApp/SalonApp.entitlements", "CODE_SIGN_STYLE": "Automatic", "DEVELOPMENT_TEAM": '""',
    "INFOPLIST_FILE": "SalonApp/Info.plist", "LD_RUNPATH_SEARCH_PATHS": '"$(inherited) @executable_path/Frameworks"',
    "PRODUCT_BUNDLE_IDENTIFIER": "de.salonapp.app", "PRODUCT_NAME": '"$(TARGET_NAME)"', "TARGETED_DEVICE_FAMILY": "1",
    "SWIFT_EMIT_LOC_STRINGS": "YES", "ENABLE_PREVIEWS": "YES",
}
w("/* Begin XCBuildConfiguration section */\n")
for cfg in ("Debug", "Release"):
    extra = {"SWIFT_OPTIMIZATION_LEVEL": '"-Onone"', "SWIFT_ACTIVE_COMPILATION_CONDITIONS": "DEBUG", "ONLY_ACTIVE_ARCH": "YES",
             "DEBUG_INFORMATION_FORMAT": "dwarf"} if cfg == "Debug" else \
            {"SWIFT_COMPILATION_MODE": "wholemodule", "VALIDATE_PRODUCT": "YES", "DEBUG_INFORMATION_FORMAT": '"dwarf-with-dsym"'}
    w(f"\t\t{oid('projcfg:' + cfg)} = {{isa = XCBuildConfiguration; buildSettings = {{\n{settings({**common, **extra})}\t\t\t}}; name = {cfg}; }};\n")
    w(f"\t\t{oid('tgtcfg:' + cfg)} = {{isa = XCBuildConfiguration; buildSettings = {{\n{settings(target)}\t\t\t}}; name = {cfg}; }};\n")
w("/* End XCBuildConfiguration section */\n\n")

w("/* Begin XCConfigurationList section */\n")
for lst, prefix in (("projectconfigs", "projcfg:"), ("targetconfigs", "tgtcfg:")):
    w(f"\t\t{oid(lst)} = {{isa = XCConfigurationList; buildConfigurations = (\n\t\t\t\t{oid(prefix + 'Debug')},\n\t\t\t\t{oid(prefix + 'Release')},\n"
      f"\t\t\t); defaultConfigurationIsVisible = 0; defaultConfigurationName = Release; }};\n")
w("/* End XCConfigurationList section */\n")
w(f"\t}};\n\trootObject = {oid('project')};\n}}\n")

out = os.path.join(ROOT, "SalonApp.xcodeproj")
os.makedirs(out, exist_ok=True)
with open(os.path.join(out, "project.pbxproj"), "w", encoding="utf-8", newline="\n") as fh:
    fh.write("".join(lines))
print(f"{len(swift)} Swift-Dateien, {len(resources)} Ressourcen -> {out}/project.pbxproj")
