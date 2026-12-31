"""Build from the shared client sources and a stock Electron x64 archive."""
import argparse
import dialog_rules
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

SRC = Path(__file__).resolve().parent
ROOT = SRC.parent
WEB = ROOT / "web"
DIST = SRC / "dist"
ANDROID = ROOT / "android/app/src/main"
ELECTRON = "electron-v43.3.0-win32-x64.zip"
DIGEST = "18528bedc6a9b04bdc5efb7b803cbc3cb0e5ea6415d54046e23d464d89a00da9"

def presets():
    java = (ANDROID / "java/cn/moon/pet/AiSettings.java").read_text("utf-8")
    items = []
    pattern = r'new Preset\((CN|GLOBAL|HUB),"([^"]+)","([^"]+)",(\w+),\s*List.of\(([^)]+)\)(?:,\s*(Set|List).of\(([^)]+)\))?\)'
    for category, name, url, protocol, models, kind, other in re.findall(pattern, java):
        chat = re.findall(r'"([^"]+)"', models)
        vision = re.findall(r'"([^"]+)"', other)
        if kind != "List":
            vision = [m for m in chat if m not in vision]
        items.append(dict(group={"CN":"国内服务","GLOBAL":"海外服务","HUB":"聚合平台"}[category],
                          name=name, url=url, protocol=protocol, chat=chat, vision=vision))
    if len(items) != java.count("new Preset("):
        raise ValueError("服务商列表解析不完整")
    return items

def build(runtime, out):
    app = out / "resources/app"
    if not (out / "哥伦比娅.exe").exists():
        if not runtime:
            runtime = next((Path(os.environ["LOCALAPPDATA"]) / "electron/Cache").rglob(ELECTRON), None)
        if not runtime or hashlib.sha256(Path(runtime).read_bytes()).hexdigest() != DIGEST:
            raise ValueError("请用 --electron 指定官方 " + ELECTRON)
        with zipfile.ZipFile(runtime) as archive:
            archive.extractall(out)
        (out / "electron.exe").rename(out / "哥伦比娅.exe")
        (out / "resources/default_app.asar").unlink(missing_ok=True)
    app.mkdir(parents=True, exist_ok=True)
    (app / "public/assets").mkdir(parents=True, exist_ok=True)
    for name in ("index.html", "style.css", "vault.js", "relationship.js", "stage-drag.js"):
        shutil.copy2(WEB / "public" / name, app / "public" / name)
    page = app / "public/index.html"
    html = page.read_text("utf-8").replace("轻触互动 · 左右拖动", "点点我，或拉着我挪个位置。").replace("正在打开本地记忆", "我翻翻上次聊到哪儿了。").replace("和她说点什么", "想和我聊点什么").replace(">连接中<", ">我来了…<")
    html = html.replace("哥伦比娅 · 月下私语", "哥伦比娅 Plus · 月下私语")
    page.write_text(html.replace("</head>", '<link rel="stylesheet" href="desktop.css">\n</head>'), "utf-8")
    for name in ("upstream.js", "story.js", "profile.js"):
        shutil.copy2(WEB / name, app / name)
    subprocess.run(["node", str(WEB / "sync.js"), str(app)], check=True)
    dialog_rules.stage(ANDROID / "java/cn/moon/pet", app / "data/dialog-rules.json")
    version = json.loads((app / "data/version.json").read_text())["version"]
    (app / "data/providers.json").write_text(json.dumps(presets(), ensure_ascii=False), "utf-8")
    shutil.copytree(SRC / "app", app, dirs_exist_ok=True)
    manifest = app / "package.json"
    package = json.loads(manifest.read_text("utf-8"))
    package["version"] = version if version.count(".") == 2 else version + ".0"
    manifest.write_text(json.dumps(package, ensure_ascii=False, indent=2), "utf-8")
    compiler = Path(os.environ["WINDIR"]) / "Microsoft.NET/Framework64/v4.0.30319/csc.exe"
    subprocess.run([str(compiler), "/nologo", "/optimize+", "/r:System.Web.Extensions.dll", "/r:System.Windows.Forms.dll",
                    "/out:" + str(app / "WindowBounds.exe"), str(SRC / "WindowBounds.cs")], check=True)
    shutil.copy2(SRC / "使用说明.md", out / "使用说明.md")
    return version

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--electron", type=Path)
    parser.add_argument("--icon", type=Path, help="与 --rcedit 配合使用的自备 .ico")
    parser.add_argument("--rcedit", type=Path, help="可选的 Windows exe 图标和版本资源编辑器")
    parser.add_argument("--unpacked", action="store_true")
    args = parser.parse_args()
    DIST.mkdir(exist_ok=True)
    # Archives always use a fresh runtime. Local overrides in an unpacked installation stay local.
    with tempfile.TemporaryDirectory(prefix="pack-", dir=DIST) as temp_out:
        out = DIST / "Windows-x64" if args.unpacked else Path(temp_out)
        version = build(args.electron, out)
        if args.rcedit:
            with tempfile.TemporaryDirectory(prefix="moon-brand-") as temp:
                work = Path(temp)
                shutil.copy2(out / "哥伦比娅.exe", work / "app.exe")
                icon_args = ["--set-icon", str(args.icon.resolve())] if args.icon else []
                subprocess.run([str(args.rcedit.resolve()), "app.exe",
                                *icon_args,
                                "--set-version-string", "ProductName", "哥伦比娅",
                                "--set-version-string", "FileDescription", "哥伦比娅 · 月下私语",
                                "--set-version-string", "OriginalFilename", "哥伦比娅.exe",
                                "--set-product-version", version + ".0",
                                "--set-file-version", version + ".0"], cwd=work, check=True)
                shutil.copy2(work / "app.exe", out / "哥伦比娅.exe")
        if not args.unpacked:
            target = DIST / f"Columbina-{version}-Windows-x64.zip"
            temp = target.with_suffix(".zip.tmp")
            with zipfile.ZipFile(temp, "w", zipfile.ZIP_DEFLATED, compresslevel=4) as archive:
                for file in out.rglob("*"):
                    if file.is_file():
                        archive.write(file, "哥伦比娅电脑版" / file.relative_to(out))
            temp.replace(target)
