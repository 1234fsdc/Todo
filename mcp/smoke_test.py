"""MCP server 冒烟测试：起一个真进程，走 stdio 调三个工具，断言结果。

用法（在 mcp/ 目录下）：
    .venv/Scripts/python.exe smoke_test.py

需要 .env 里的 TODOS_API_BASE / TODOS_AGENT_TOKEN，以及出网用的 HTTPS_PROXY。
"""

import asyncio
import json
import os
import pathlib
import sys

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client

HERE = pathlib.Path(__file__).parent


def payload_of(result):
    """优先取结构化内容；SDK 没给就退回解析文本块。"""
    if result.structured_content:
        return result.structured_content
    for block in result.content:
        text = getattr(block, "text", None)
        if text:
            try:
                return json.loads(text)
            except json.JSONDecodeError:
                continue
    return {}


def load_env():
    """从 .env 读配置；没有就报清楚缺什么。"""
    env = {**os.environ}
    env.setdefault("HTTPS_PROXY", "http://127.0.0.1:7890")
    envfile = HERE / ".env"
    if envfile.exists():
        for line in envfile.read_text(encoding="utf-8").splitlines():
            if "=" in line and not line.strip().startswith("#"):
                k, v = line.split("=", 1)
                env[k.strip()] = v.strip()
    missing = [k for k in ("TODOS_API_BASE", "TODOS_AGENT_TOKEN") if not env.get(k)]
    if missing:
        sys.exit(f"缺少环境变量：{', '.join(missing)}（写进 mcp/.env）")
    return env


async def main():
    env = load_env()
    params = StdioServerParameters(
        command=sys.executable,
        args=[str(HERE / "todos_mcp.py")],
        env=env,
        cwd=str(HERE),
    )

    async with stdio_client(params) as (read, write):
        async with ClientSession(read, write) as session:
            await session.initialize()

            tools = await session.list_tools()
            names = sorted(t.name for t in tools.tools)
            print("工具:", names)
            assert names == ["get_todo", "list_todos", "search_todos"], "工具集不对"

            # 1) 列表
            r = await session.call_tool("list_todos", {"status": "pending", "limit": 5})
            payload = payload_of(r)
            print("list_todos:", payload.get("count"), "条")
            assert "error" not in payload, payload
            assert payload["count"] >= 1, "云端应有 seed 数据"

            # 2) 搜索
            r = await session.call_tool("search_todos", {"query": "牛奶"})
            payload = payload_of(r)
            print("search_todos('牛奶'):", payload.get("count"), "条", [i["title"] for i in payload.get("items", [])])
            assert payload.get("count") == 1, "应只命中「买牛奶」"

            # 3) 取单条
            todo_id = payload["items"][0]["id"]
            r = await session.call_tool("get_todo", {"id": todo_id})
            payload = payload_of(r)
            print("get_todo:", payload.get("todo"))
            assert payload["todo"] and payload["todo"]["title"] == "买牛奶", payload

            # 4) 不存在的 id 要如实说没有，不能编
            r = await session.call_tool("get_todo", {"id": "no_such_id"})
            payload = payload_of(r)
            assert payload.get("todo") is None, payload
            print("get_todo(不存在):", payload.get("note"))

            # 5) 搜不到就是 0 条，不能造
            r = await session.call_tool("search_todos", {"query": "这条肯定不存在xyz"})
            payload = payload_of(r)
            assert payload.get("count") == 0, payload
            print("search_todos(空结果): count=0 ✓")

    print("\n全部通过")


async def check_error_path():
    """后端不可达时必须返回 {error}，不能假装成功、也不能把工具调用搞崩。"""
    env = load_env()
    env["TODOS_API_BASE"] = "https://no-such-host.invalid"
    params = StdioServerParameters(
        command=sys.executable, args=[str(HERE / "todos_mcp.py")], env=env, cwd=str(HERE)
    )
    async with stdio_client(params) as (read, write):
        async with ClientSession(read, write) as session:
            await session.initialize()
            result = await session.call_tool("list_todos", {"limit": 3})
            payload = payload_of(result)
            assert "error" in payload, f"后端挂了却没报错: {payload}"
            assert result.is_error is False, "不应把业务错误升级成工具调用失败"
            print("后端不可达 →", payload["error"][:70])


if __name__ == "__main__":
    asyncio.run(main())
    asyncio.run(check_error_path())
    print("错误路径通过")
