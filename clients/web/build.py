"""Package an offline-ready Web server with only its runtime files."""
from pathlib import Path
import shutil
import subprocess
import tempfile
import zipfile
import json

WEB = Path(__file__).resolve().parent

def build():
    version = json.loads((WEB.parent / "release.json").read_text())["version"]
    dist = WEB / "dist"
    dist.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dist) as temp:
        app = Path(temp) / "web"
        app.mkdir()
        for name in ("server.js", "settings.js", "upstream.js", "conversation.js", "profile.js",
                     "story.js", "share.js", "probe.js", ".env.example", "使用说明.md",
                     "开启分享.cmd", "停止分享.cmd", "加密保存密钥.cmd", "启动网站.cmd"):
            shutil.copyfile(WEB / name, app / name)
        public = app / "public"
        public.mkdir()
        for name in ("app.js", "index.html", "style.css", "vault.js", "memory.js", "relationship.js", "stage-drag.js"):
            shutil.copyfile(WEB / "public" / name, public / name)
        package = {"name":"columbina-web","private":True,"version":version if version.count(".")==2 else version+".0",
                   "scripts":{"start":"node server.js"},"engines":{"node":">=24"}}
        (app / "package.json").write_text(json.dumps(package,indent=2), "utf-8")
        subprocess.run(["node", str(WEB / "sync.js"), str(app)], check=True)
        archive = Path(temp) / "client.zip"
        with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED) as out:
            for file in app.rglob("*"):
                if file.is_file():
                    out.write(file, file.relative_to(app))
        archive.replace(dist / f"Columbina-{version}-Web.zip")

if __name__ == "__main__":
    build()
