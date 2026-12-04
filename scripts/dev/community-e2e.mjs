// End-to-end check of every community feature through the Gateway, against the local Compose stack and the demo
// data (DEMO_DATA_ENABLED=true). Usage: node scripts/dev/community-e2e.mjs [idOfAnOldFreePost]
// Env: GATEWAY (default http://localhost:8080), ADMIN_EMAIL (an ADMIN account with password 12345678).
const G = process.env.GATEWAY ?? 'http://localhost:8080'
const ID = { free: '00000000-0000-0000-0000-000000001011', points: '00000000-0000-0000-0000-000000001012', premium: '00000000-0000-0000-0000-000000001013' }
const OLD_FREE_POST = process.argv[2]
let pass = 0, fail = 0
const check = (name, ok, extra = '') => { ok ? pass++ : fail++; console.log(`${ok ? 'PASS' : 'FAIL'}  ${name}${ok ? '' : `  -> ${extra}`}`) }
const sleep = (ms) => new Promise((r) => setTimeout(r, ms))

async function call(method, path, token, body) {
  const res = await fetch(G + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: body === undefined ? undefined : JSON.stringify(body) })
  const text = await res.text()
  let json = null; try { json = text ? JSON.parse(text) : null } catch { /* not json */ }
  return { status: res.status, json, text }
}
async function login(email) {
  const r = await call('POST', '/auth/login', null, { email, password: '12345678' })
  if (!r.json?.accessToken) throw new Error(`login ${email} failed: ${r.status} ${r.text}`)
  return r.json.accessToken
}
const feed = async (t, q = '') => (await call('GET', `/api/community/posts?size=50${q}`, t)).json?.content ?? []

const F = await login('free@ielts.demo'), P = await login('points@ielts.demo'), R = await login('premium@ielts.demo')
const A = await login(process.env.ADMIN_EMAIL ?? 'admin@ielts.demo').catch(() => null)
if (!A) console.log('SKIP  admin checks: admin login failed (set ADMIN_EMAIL to an ADMIN account with password 12345678)')

// Feed and pagination
const all = await feed(F)
check('feed ALL returns only share cards', all.length > 0 && all.every((p) => p.kind === 'TEMPLATE' && p.share?.code), JSON.stringify(all.map((p) => p.kind)))
const page1 = await call('GET', '/api/community/posts?size=2', F)
const page2 = await call('GET', `/api/community/posts?size=2&cursor=${encodeURIComponent(page1.json?.nextCursor ?? '')}`, F)
const ids12 = [...(page1.json?.content ?? []), ...(page2.json?.content ?? [])].map((p) => p.id)
check('cursor pagination: page 1 has next, pages do not overlap', page1.json?.hasNext === true && new Set(ids12).size === ids12.length && ids12.length === 4, JSON.stringify({ p1: page1.json?.hasNext, ids12 }))
const following = await feed(F, '&scope=FOLLOWING')
check('FOLLOWING feed holds only followed authors', following.length > 0 && following.every((p) => [ID.points, ID.premium].includes(p.authorId)), JSON.stringify(following.map((p) => p.authorId)))
check('cards carry all four reaction counts', all.every((p) => ['HEART', 'CONGRATS', 'CHEER', 'FIRE'].every((k) => typeof p.reactionCounts?.[k] === 'number')))
check('legacy filters (q, category, pagination) are ignored, not errors', (await call('GET', '/api/community/posts?pagination=page&category=QUESTION&q=hi', F)).status === 200)
check('feed without login is 401', (await call('GET', '/api/community/posts')).status === 401)

// Profile and user cards
const prof = await call('GET', `/api/community/users/${ID.premium}/profile`, F)
check('public profile shows the display name', prof.status === 200 && prof.json?.displayName === 'Thu Hà', `${prof.status} ${prof.json?.displayName}`)
const userCards = (await call('GET', `/api/community/users/${ID.premium}/posts?size=20`, F)).json?.content ?? []
check('user cards list only that author', userCards.length >= 3 && userCards.every((p) => p.authorId === ID.premium))

// Sharing
const notEarned = await call('POST', '/api/community/shares', F, { type: 'BADGE', code: 'STREAK_30' })
check('share unearned badge is 403 ACHIEVEMENT_NOT_EARNED with Vietnamese message', notEarned.status === 403 && notEarned.json?.details?.code === 'ACHIEVEMENT_NOT_EARNED' && /chưa đạt/.test(notEarned.json?.message ?? ''), notEarned.text)
const bad = await call('POST', '/api/community/shares', R, { type: 'BADGE', code: 'streak 7' })
check('malformed code is 400', bad.status === 400, `${bad.status}`)
const s1 = await call('POST', '/api/community/shares', R, { type: 'BADGE', code: 'KP_MAINTAIN_10' })
const s2 = await call('POST', '/api/community/shares', R, { type: 'BADGE', code: 'KP_MAINTAIN_10' })
check('first share 201, second share 200 with the same card', s1.status === 201 && s2.status === 200 && s1.json?.id === s2.json?.id, `${s1.status} ${s2.status}`)
check('card copies value from Learning', s1.json?.share?.value === 10 && s1.json?.body === '', JSON.stringify(s1.json?.share))
const cardId = s1.json?.id

// Reactions
const getCard = async (t) => (await call('GET', `/api/community/posts/${cardId}`, t)).json
const before = await call('GET', `/api/notifications/unread-count`, R)
check('give HEART is 204', (await call('PUT', `/api/community/posts/${cardId}/reactions/HEART`, F)).status === 204)
let c = await getCard(F)
check('viewer sees own HEART and count 1', c?.myReaction === 'HEART' && c?.reactionCounts?.HEART === 1, JSON.stringify(c?.reactionCounts))
check('switch to FIRE replaces HEART', (await call('PUT', `/api/community/posts/${cardId}/reactions/FIRE`, F)).status === 204 && (c = await getCard(F)) && c.myReaction === 'FIRE' && c.reactionCounts.HEART === 0 && c.reactionCounts.FIRE === 1, JSON.stringify(c?.reactionCounts))
check('repeating FIRE changes nothing', (await call('PUT', `/api/community/posts/${cardId}/reactions/FIRE`, F)).status === 204 && (await getCard(F)).reactionCounts.FIRE === 1)
const recent = (await getCard(R))?.recentReactors ?? []
check('author sees the reactor in recentReactors', recent.some((p) => p.id === ID.free), JSON.stringify(recent))
check('retired reaction type LIKE is 400', (await call('PUT', `/api/community/posts/${cardId}/reactions/LIKE`, F)).status === 400)
check('unknown reaction type is 400', (await call('PUT', `/api/community/posts/${cardId}/reactions/ANGRY`, F)).status === 400)
let after = null
for (let i = 0; i < 15; i++) { after = await call('GET', `/api/notifications/unread-count`, R); if ((after.json?.count ?? after.json?.unread ?? 0) > (before.json?.count ?? before.json?.unread ?? 0)) break; await sleep(1000) }
check('author gets a notification for the reaction', JSON.stringify(after?.json) !== JSON.stringify(before?.json), `${JSON.stringify(before?.json)} -> ${JSON.stringify(after?.json)}`)
check('take back FIRE is 204 and clears it', (await call('DELETE', `/api/community/posts/${cardId}/reactions/FIRE`, F)).status === 204 && (await getCard(F)).myReaction == null)
if (OLD_FREE_POST) {
  check('old free post is hidden from other learners (404)', (await call('GET', `/api/community/posts/${OLD_FREE_POST}`, F)).status === 404)
  check('old free post takes no reaction', [400, 404].includes((await call('PUT', `/api/community/posts/${OLD_FREE_POST}/reactions/HEART`, F)).status))
}

// Moderation
if (A) {
check('admin hides a card', (await call('PUT', `/api/community/posts/${cardId}/status`, A, { status: 'HIDDEN' })).status === 200)
check('hidden card is 404 for learners and gone from feed', (await call('GET', `/api/community/posts/${cardId}`, F)).status === 404 && !(await feed(F)).some((p) => p.id === cardId))
check('admin restores the card', (await call('PUT', `/api/community/posts/${cardId}/status`, A, { status: 'ACTIVE' })).status === 200 && (await feed(F)).some((p) => p.id === cardId))
}
check('learner cannot hide a card', (await call('PUT', `/api/community/posts/${cardId}/status`, F, { status: 'HIDDEN' })).status === 403)

// Delete
check('another learner cannot delete the card', (await call('DELETE', `/api/community/posts/${cardId}`, F)).status === 403)
check('author deletes own card (204), then it is 404', (await call('DELETE', `/api/community/posts/${cardId}`, R)).status === 204 && (await call('GET', `/api/community/posts/${cardId}`, F)).status === 404)
const again = await call('POST', '/api/community/shares', R, { type: 'BADGE', code: 'KP_MAINTAIN_10' })
check('after deleting, the same achievement can be shared again (201, new id)', again.status === 201 && again.json?.id !== cardId, `${again.status}`)
await call('DELETE', `/api/community/posts/${again.json?.id}`, R) // leave KP_MAINTAIN_10 unshared for manual tests

// Follow
check('unfollow is 204 and FOLLOWING feed drops that author', (await call('DELETE', `/api/community/users/${ID.points}/follow`, F)).status === 204 && !(await feed(F, '&scope=FOLLOWING')).some((p) => p.authorId === ID.points))
const rel = await call('GET', `/api/community/users/${ID.points}/relationship`, F)
check('relationship shows not following', rel.json?.following === false, JSON.stringify(rel.json))
check('follow again is 204', (await call('POST', `/api/community/users/${ID.points}/follow`, F)).status === 204 && (await feed(F, '&scope=FOLLOWING')).some((p) => p.authorId === ID.points))
const followers = await call('GET', `/api/community/users/${ID.points}/followers`, F)
check('followers list includes the follower', (followers.json?.content ?? []).some((p) => p.id === ID.free), JSON.stringify(followers.json))

// Block
check('block is 204', (await call('POST', `/api/community/blocks/${ID.premium}`, F)).status === 204)
check('blocked author vanishes from feed and profile is 404', !(await feed(F)).some((p) => p.authorId === ID.premium) && (await call('GET', `/api/community/users/${ID.premium}/profile`, F)).status === 404)
{ const r = await call('PUT', `/api/community/posts/00000000-0000-0000-0000-00000000c002/reactions/HEART`, F); check('cannot react across a block (403 USER_BLOCKED)', r.status === 403 && r.json?.details?.code === 'USER_BLOCKED', `${r.status} ${r.text}`) }
check('blocked list shows the user', ((await call('GET', '/api/community/blocks', F)).json?.content ?? []).some((p) => p.id === ID.premium))
check('unblock is 204 and the feed shows the author again', (await call('DELETE', `/api/community/blocks/${ID.premium}`, F)).status === 204 && (await feed(F)).some((p) => p.authorId === ID.premium))
await call('POST', `/api/community/users/${ID.premium}/follow`, F) // blocking drops follows; put the demo follow back

// Retired routes
for (const [m, path] of [['POST', '/api/community/posts'], ['GET', `/api/community/posts/${ID.free}/comments`], ['POST', '/api/community/reports'], ['GET', '/api/community/admin/reports'], ['GET', '/api/community/posts/bookmarked'], ['GET', '/api/community/users/mention-suggestions?q=ab']]) {
  const r = await call(m, path, m === 'GET' && path.includes('admin') && A ? A : F, m === 'POST' ? {} : undefined)
  check(`retired ${m} ${path} is 410 FEATURE_RETIRED`, r.status === 410 && r.json?.details?.code === 'FEATURE_RETIRED', `${r.status}`)
}

// Learning side
check('Learning streak and badges answer 200', (await call('GET', '/api/learning/me/streak', R)).status === 200 && (await call('GET', '/api/learning/me/badges', R)).status === 200)

console.log(`\n${pass} passed, ${fail} failed`)
process.exit(fail ? 1 : 0)
