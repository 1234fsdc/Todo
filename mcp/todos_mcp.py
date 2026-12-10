"""待办 MCP server：把云端的待办以 3 个只读工具暴露给 agent。

内部只依赖 TodoStore 这三个方法。将来换后端（直连 SQLite、adb 读手机、换表结构）
只改一个子类，工具定义和 Hermes 那边的配置都不用动。

环境变量：
  TODOS_API_BASE     Worker 地址，例如 https://todos-api.example.workers.dev
  TODOS_AGENT_TOKEN  只读 token（写权限的 token 不进这里）
  HTTPS_PROXY        可选，走代理才能出网时设置
"""

import json
import os
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime

from mcp.server.mcpserver import MCPServer

# Cloudflare 会拒掉 Python-urllib 的默认 UA（403，错误码 1010），必须自带
UA = "Mozilla/5.0 (compatible; Hermes-Todos/1.0)"


class TodoError(RuntimeError):
    """后端不可用或返回异常，转成给模型看的错误文本。"""


class TodoStore:
    """MCP 只认这三个方法，具体后端藏在子类里。"""

    def list(self, status="all", due_before=None, limit=20):
        raise NotImplementedError

    def search(self, query, limit=20):
        raise NotImplementedError

    def get(self, todo_id):
        raise NotImplementedError


class HttpTodoStore(TodoStore):
    def __init__(self, base, token, timeout=20):
        if not base or not token:
            raise TodoError("未配置 TODOS_API_BASE 或 TODOS_AGENT_TOKEN")
        self.base = base.rstrip("/")
        self.token = token
        self.timeout = timeout

    def _get(self, params):
        qs = urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})
        req = urllib.request.Request(
            f"{self.base}/agent/todos?{qs}",
            headers={"Authorization": f"Bearer {self.token}", "User-Agent": UA},
        )
        try:
            with urllib.request.urlopen(req, timeout=self.timeout) as r:
                return json.loads(r.read().decode("utf-8")).get("items", [])
        except urllib.error.HTTPError as e:
            raise TodoError(f"后端返回 HTTP {e.code}") from e
        except urllib.error.URLError as e:
            raise TodoError(f"连不上后端：{e.reason}") from e
        except json.JSONDecodeError as e:
            raise TodoError("后端返回的不是合法 JSON") from e

    def list(self, status="all", due_before=None, limit=20):
        return self._get({"status": status, "due_before": due_before, "limit": limit})

    def search(self, query, limit=20):
        return self._get({"q": query, "limit": limit})

    def get(self, todo_id):
        items = self._get({"id": todo_id, "limit": 1})
        return items[0] if items else None


def _store():
    return HttpTodoStore(
        os.environ.get("TODOS_API_BASE", ""),
        os.environ.get("TODOS_AGENT_TOKEN", ""),
    )


def _shape(t):
    """给模型看的形状：epoch 毫秒人读不懂，补一个本地时间字符串。"""
    return {
        "id": t["id"],
        "title": t["title"],
        "category": t["category"],
        "done": t["completed"],
        "pinned": t["isPinned"],
        "due": datetime.fromtimestamp(t["dueDate"] / 1000).strftime("%Y-%m-%d %H:%M")
        if t.get("dueDate")
        else None,
    }


server = MCPServer(
    "todos",
    instructions="查询用户自己的待办事项。只读，不能增删改。",
)


def _run(fn):
    """统一的错误出口：任何失败都返回 {error}，不抛异常让模型去猜。"""
    try:
        return fn()
    except TodoError as e:
        return {"error": str(e)}
    except Exception as e:  # 兜底，绝不让工具调用崩掉整个 server
        return {"error": f"{type(e).__name__}: {e}"}


@server.tool(
    description="列出待办事项。status 取 all/pending/done；due_before 是 epoch 毫秒，只返回该时刻之前到期的；limit 默认 20，最多 100。"
)
def list_todos(status: str = "all", due_before: int | None = None, limit: int = 20) -> dict:
    def go():
        items = _store().list(status=status, due_before=due_before, limit=limit)
        return {"count": len(items), "items": [_shape(t) for t in items]}

    return _run(go)


@server.tool(description="按关键词搜索待办，匹配标题或分类。")
def search_todos(query: str, limit: int = 20) -> dict:
    def go():
        items = _store().search(query=query, limit=limit)
        return {"count": len(items), "items": [_shape(t) for t in items]}

    return _run(go)


@server.tool(description="按 id 取单条待办的完整信息。id 从 list_todos 或 search_todos 的结果里拿。")
def get_todo(id: str) -> dict:
    def go():
        t = _store().get(id)
        return {"todo": _shape(t)} if t else {"todo": None, "note": "没有这个 id 的待办"}

    return _run(go)


if __name__ == "__main__":
    server.run(transport="stdio")
