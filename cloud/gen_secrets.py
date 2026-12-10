"""生成设备 token 与只读 agent token，写入 .dev.vars（已被 gitignore），
并把各自的 SHA-256 摘要写到 .hashes.tmp 供 wrangler secret put 使用。"""

import hashlib
import pathlib
import secrets

dev = secrets.token_hex(32)
agent = secrets.token_hex(32)

pathlib.Path(".dev.vars").write_text(
    f"DEVICE_TOKEN={dev}\nAGENT_TOKEN={agent}\n", encoding="utf-8"
)
pathlib.Path(".hashes.tmp").write_text(
    f"{hashlib.sha256(dev.encode()).hexdigest()}\n"
    f"{hashlib.sha256(agent.encode()).hexdigest()}\n",
    encoding="utf-8",
)
# 只打印长度和前 4 位，确认生成成功但不泄露
print(f"device token {len(dev)} 字符，前缀 {dev[:4]}…")
print(f"agent  token {len(agent)} 字符，前缀 {agent[:4]}…")
