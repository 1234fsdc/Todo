/**
 * 待办同步 API。
 *
 * 两条路由刻意分开：
 *   /todos        可写 —— 只给 App 用，凭 DEVICE_TOKEN
 *   /agent/todos  只读 —— 只给 MCP 用，凭 AGENT_TOKEN
 * 这样即使 agent 那边的 token 泄露，也改不动你的待办。
 *
 * 鉴权用常量比较 SHA-256 摘要，不做 JWT 验签 —— Workers 免费层每次请求只有 10ms CPU。
 */

const JSON_HEADERS = { 'content-type': 'application/json; charset=utf-8' };

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    try {
      if (url.pathname === '/todos' && request.method === 'GET') {
        return await pullTodos(request, env, url);
      }
      if (url.pathname === '/todos' && request.method === 'POST') {
        return await pushTodos(request, env);
      }
      if (url.pathname === '/agent/todos' && request.method === 'GET') {
        return await agentQuery(request, env, url);
      }
      return json({ error: 'not found' }, 404);
    } catch (e) {
      return json({ error: String((e && e.message) || e) }, 500);
    }
  },
};

// ---------- 鉴权 ----------

async function sha256hex(text) {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, '0')).join('');
}

async function authorized(request, secretHash) {
  if (!secretHash) return false;
  const header = request.headers.get('authorization') || '';
  const m = header.match(/^Bearer\s+(.+)$/i);
  if (!m) return false;
  return (await sha256hex(m[1].trim())) === secretHash;
}

// ---------- 行 <-> 线上格式 ----------
// App 直接发自己的 Todo 对象，转换全部收在这一层，两端都不必知道对方的字段名。

function rowToWire(r) {
  return {
    id: r.id,
    title: r.title,
    completed: r.done === 1,
    isPinned: r.is_pinned === 1,
    pinnedTime: r.pinned_at,
    createTime: r.created_at,
    dueDate: r.due_at === null ? null : r.due_at,
    category: r.category,
    updatedAt: r.updated_at,
    deletedAt: r.deleted_at === null ? null : r.deleted_at,
  };
}

/** 校验并转成绑定参数；缺 id 或 title 的行直接丢弃，不让坏数据进库 */
function wireToBind(t, deviceId) {
  if (!t || typeof t.id !== 'string' || !t.id) return null;
  if (typeof t.title !== 'string' || !t.title) return null;
  const num = (v, d) => (typeof v === 'number' && Number.isFinite(v) ? v : d);
  return [
    t.id,
    deviceId,
    t.title,
    typeof t.category === 'string' && t.category ? t.category : '全部',
    t.completed ? 1 : 0,
    t.isPinned ? 1 : 0,
    num(t.pinnedTime, 0),
    typeof t.dueDate === 'number' ? t.dueDate : null,
    num(t.createTime, Date.now()),
    num(t.updatedAt, Date.now()),
    typeof t.deletedAt === 'number' ? t.deletedAt : null,
  ];
}

const UPSERT = `INSERT INTO todos
  (id, device_id, title, category, done, is_pinned, pinned_at, due_at, created_at, updated_at, deleted_at)
  VALUES (?,?,?,?,?,?,?,?,?,?,?)
  ON CONFLICT(id) DO UPDATE SET
    device_id  = excluded.device_id,
    title      = excluded.title,
    category   = excluded.category,
    done       = excluded.done,
    is_pinned  = excluded.is_pinned,
    pinned_at  = excluded.pinned_at,
    due_at     = excluded.due_at,
    updated_at = excluded.updated_at,
    deleted_at = excluded.deleted_at
  WHERE excluded.updated_at > todos.updated_at`;

// ---------- 可写：App 同步 ----------

async function pullTodos(request, env, url) {
  if (!(await authorized(request, env.DEVICE_TOKEN_HASH))) return json({ error: 'unauthorized' }, 401);

  const since = Number(url.searchParams.get('since') || 0) || 0;
  const { results } = await env.DB
    .prepare('SELECT * FROM todos WHERE updated_at > ? ORDER BY updated_at ASC LIMIT 500')
    .bind(since)
    .all();

  return json({ items: results.map(rowToWire), serverTime: Date.now() });
}

async function pushTodos(request, env) {
  if (!(await authorized(request, env.DEVICE_TOKEN_HASH))) return json({ error: 'unauthorized' }, 401);

  const body = await request.json().catch(() => null);
  const items = Array.isArray(body?.items) ? body.items : null;
  if (!items) return json({ error: 'body 需要 {items: [...]}' }, 400);
  if (items.length > 500) return json({ error: '单次最多 500 条' }, 400);

  const deviceId = typeof body?.deviceId === 'string' ? body.deviceId.slice(0, 64) : '';
  const stmts = items.map(wireToBind).filter(Boolean).map((args) => env.DB.prepare(UPSERT).bind(...args));
  if (stmts.length) await env.DB.batch(stmts);

  return json({ accepted: stmts.length, skipped: items.length - stmts.length, serverTime: Date.now() });
}

// ---------- 只读：agent 查询 ----------

async function agentQuery(request, env, url) {
  if (!(await authorized(request, env.AGENT_TOKEN_HASH))) return json({ error: 'unauthorized' }, 401);

  const status = url.searchParams.get('status') || 'all';
  const q = (url.searchParams.get('q') || '').trim();
  const id = (url.searchParams.get('id') || '').trim();
  const dueBefore = Number(url.searchParams.get('due_before') || 0) || 0;
  const limit = Math.min(Math.max(Number(url.searchParams.get('limit') || 20) || 20, 1), 100);

  const where = ['deleted_at IS NULL'];
  const binds = [];

  // 单条查询走主键，别让 MCP 拿去扫列表
  if (id) {
    where.push('id = ?');
    binds.push(id);
  }

  if (status === 'pending') where.push('done = 0');
  else if (status === 'done') where.push('done = 1');

  // 「今天有什么」靠它：截止时间早于给定时刻的才算
  if (dueBefore > 0) {
    where.push('due_at IS NOT NULL AND due_at <= ?');
    binds.push(dueBefore);
  }

  if (q) {
    where.push('(title LIKE ? OR category LIKE ?)');
    const like = `%${q.replace(/[%_]/g, (c) => '\\' + c)}%`;
    binds.push(like, like);
  }

  const sql = `SELECT * FROM todos WHERE ${where.join(' AND ')}
               ORDER BY (due_at IS NULL), due_at ASC, created_at DESC LIMIT ?`;
  const { results } = await env.DB.prepare(sql).bind(...binds, limit).all();

  return json({ items: results.map(rowToWire), count: results.length });
}

// ---------- 工具 ----------

function json(obj, status = 200) {
  return new Response(JSON.stringify(obj), { status, headers: JSON_HEADERS });
}
