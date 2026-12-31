"""Share protocol instructions, not user data or a private character profile."""
import json
import re

def stage(java, destination):
    def source(name):
        return (java / (name + ".java")).read_text("utf-8")

    def block(name, key):
        match = re.search(key + r'\s*=\s*"""(.*?)"""', source(name), re.S)
        return match[1].replace("        ", "").strip()

    rules = {
        "intimacy": block("Intimacy", "PROMPT"),
        "scene": block("Scene", "GUIDE"),
        "care": dict(re.findall(r'case "(\d\d:\d\d)" -> "([^"]+)";', source("Care"))),
        "memoryGuide": json.loads(re.search(r'GUIDE=("[^\n]+");', source("MemoryRules"))[1]),
    }
    if not all(rules.values()):
        raise ValueError("Missing Android conversation rules")
    destination.write_text(json.dumps(rules, ensure_ascii=False, indent=2), "utf-8")
