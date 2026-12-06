// 냠냠꿀꺽 Firestore 보안 규칙 테스트. 실제 키 없이 Firebase 에뮬레이터에서 돈다.
//   cd apps/android/family-meds/rules-test && npm install && npm test
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  doc, getDoc, getDocs, setDoc, updateDoc, deleteDoc, collection, query, where,
  writeBatch, serverTimestamp, Timestamp, onSnapshot,
} from 'firebase/firestore';

let env;
const FID = 'fam1';
const CODE = 'ABC234';

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-familymeds',
    firestore: { rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => { await env.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const db = (uid) => env.authenticatedContext(uid).firestore();
const anon = () => env.unauthenticatedContext().firestore();

async function createFamily(uid = 'alice', fid = FID) {
  const d = db(uid);
  const b = writeBatch(d);
  b.set(doc(d, 'families', fid), { name: '우리 가족', createdBy: uid, createdAt: serverTimestamp(), schema: 1, slotMinutes: { MORNING: 480 } });
  b.set(doc(d, 'families', fid, 'users', uid), { meId: 'mom', joinedAt: serverTimestamp(), code: '' });
  await b.commit();
}

async function seed(path, data) {
  await env.withSecurityRulesDisabled(async (ctx) => { await setDoc(doc(ctx.firestore(), ...path), data); });
}

const inHours = (h) => Timestamp.fromMillis(Date.now() + h * 3600_000);

async function makeInvite(uid = 'alice', code = CODE, extra = {}) {
  await setDoc(doc(db(uid), 'invites', code), {
    familyId: FID, createdBy: uid, createdAt: serverTimestamp(), expiresAt: inHours(1), uses: 0, maxUses: 10, ...extra,
  });
}

async function attempt(uid, code, count) {
  await setDoc(doc(db(uid), 'joinAttempts', uid), { code, count, at: serverTimestamp() });
}

function joinBatch(uid, code = CODE, uses = 1) {
  const d = db(uid);
  const b = writeBatch(d);
  b.set(doc(d, 'families', FID, 'users', uid), { meId: null, joinedAt: serverTimestamp(), code });
  b.update(doc(d, 'invites', code), { uses });
  return b;
}

const doseLog = (uid, extra = {}) => ({
  kind: 'dose', day: 20427, medId: 'vit', time: 'S:MORNING', memberId: 'son', at: Date.now(), by: 'mom', byUid: uid, ...extra,
});
const LOG_ID = '20427_vit_S:MORNING';

// ---------- 가족 만들기 ----------

test('가족을 만들 때 내 users 문서를 같은 묶음으로 만들면 성공', async () => {
  await assertSucceeds(createFamily());
});

test('users 문서 없이 가족 문서만 만들 수 없다', async () => {
  await assertFails(setDoc(doc(db('alice'), 'families', FID), { name: 'x', createdBy: 'alice', createdAt: serverTimestamp(), schema: 1, slotMinutes: {} }));
});

test('createdBy를 남으로 적어 가족을 만들 수 없다', async () => {
  const d = db('mallory');
  const b = writeBatch(d);
  b.set(doc(d, 'families', FID), { name: 'x', createdBy: 'alice', createdAt: serverTimestamp(), schema: 1, slotMinutes: {} });
  b.set(doc(d, 'families', FID, 'users', 'mallory'), { meId: null, joinedAt: serverTimestamp(), code: '' });
  await assertFails(b.commit());
});

test('로그인하지 않으면 아무것도 못 한다', async () => {
  await createFamily();
  await assertFails(getDoc(doc(anon(), 'families', FID)));
  await assertFails(setDoc(doc(anon(), 'families', 'f2'), { name: 'x' }));
});

// ---------- 가족 데이터 접근 ----------

test('같은 가족 구성원만 가족 데이터를 읽고 쓴다', async () => {
  await createFamily();
  const a = db('alice');
  await assertSucceeds(setDoc(doc(a, 'families', FID, 'people', 'mom'), { name: '엄마', color: 0, icon: '', order: 0 }));
  await assertSucceeds(setDoc(doc(a, 'families', FID, 'meds', 'vit'), {
    memberId: 'son', name: '비타민', amount: '1알', times: ['S:MORNING'], days: 127, memo: '', startDay: 20400, endDay: null,
  }));
  await assertSucceeds(getDoc(doc(a, 'families', FID)));
  await assertSucceeds(getDocs(collection(a, 'families', FID, 'people')));
  await assertSucceeds(getDocs(query(collection(a, 'families', FID, 'logs'), where('day', '>=', 20400))));

  const m = db('mallory');
  await assertFails(getDoc(doc(m, 'families', FID)));
  await assertFails(getDocs(collection(m, 'families', FID, 'people')));
  await assertFails(getDocs(collection(m, 'families', FID, 'meds')));
  await assertFails(getDocs(collection(m, 'families', FID, 'logs')));
  await assertFails(getDocs(collection(m, 'families', FID, 'users')));
  await assertFails(setDoc(doc(m, 'families', FID, 'people', 'x'), { name: '침입', color: 0, icon: '', order: 0 }));
  await assertFails(deleteDoc(doc(m, 'families', FID, 'people', 'mom')));
  await assertFails(getDocs(collection(m, 'families')));
});

test('다른 가족 구성원도 우리 가족 데이터는 못 본다', async () => {
  await createFamily('alice', FID);
  await createFamily('eve', 'other');
  await assertFails(getDoc(doc(db('eve'), 'families', FID)));
  await assertFails(getDocs(collection(db('eve'), 'families', FID, 'logs')));
});

test('이미 있는 가족에 "처음 만든 사람"인 척 들어올 수 없다', async () => {
  await createFamily();
  await assertFails(setDoc(doc(db('mallory'), 'families', FID, 'users', 'mallory'), { meId: null, joinedAt: serverTimestamp(), code: '' }));
});

test('남의 users 문서를 만들거나 가족 문서의 createdBy를 바꿀 수 없다', async () => {
  await createFamily();
  await assertFails(setDoc(doc(db('alice'), 'families', FID, 'users', 'friend'), { meId: null, joinedAt: serverTimestamp(), code: '' }));
  await assertFails(updateDoc(doc(db('alice'), 'families', FID), { createdBy: 'zzz' }));
  await assertSucceeds(updateDoc(doc(db('alice'), 'families', FID), { slotMinutes: { MORNING: 450, BEDTIME: 1320 } }));
  await assertFails(updateDoc(doc(db('alice'), 'families', FID), { slotMinutes: { MORNING: 5000 } }));
  await assertSucceeds(updateDoc(doc(db('alice'), 'families', FID, 'users', 'alice'), { meId: 'dad' }));
  await assertFails(updateDoc(doc(db('alice'), 'families', FID, 'users', 'alice'), { code: 'ZZZZZZ' }));
});

test('구성원 문서 형식 검사(이름 길이, 모르는 필드)', async () => {
  await createFamily();
  const a = db('alice');
  await assertFails(setDoc(doc(a, 'families', FID, 'people', 'p'), { name: 'x'.repeat(41), color: 0, icon: '', order: 0 }));
  await assertFails(setDoc(doc(a, 'families', FID, 'people', 'p'), { name: 'x', color: 0, icon: '', order: 0, admin: true }));
});

// ---------- 복용 기록과 동시 체크 ----------

test('복용 기록: 만들기·지우기는 되고, 이미 있는 기록 덮어쓰기는 거부(먼저 체크한 사람이 남음)', async () => {
  await createFamily();
  await seed(['families', FID, 'users', 'bob'], { meId: 'son', joinedAt: Timestamp.now(), code: CODE });
  await assertSucceeds(setDoc(doc(db('alice'), 'families', FID, 'logs', LOG_ID), doseLog('alice')));
  // 아들 폰이 거의 같은 때 같은 복용을 체크 → 덮어쓰기라 거부
  await assertFails(setDoc(doc(db('bob'), 'families', FID, 'logs', LOG_ID), doseLog('bob', { by: 'son' })));
  const snap = await getDoc(doc(db('bob'), 'families', FID, 'logs', LOG_ID));
  if (snap.data().by !== 'mom') throw new Error('먼저 체크한 엄마가 남아야 함');
  // 체크 해제(삭제) 후 다시 체크는 된다
  await assertSucceeds(deleteDoc(doc(db('bob'), 'families', FID, 'logs', LOG_ID)));
  await assertSucceeds(setDoc(doc(db('bob'), 'families', FID, 'logs', LOG_ID), doseLog('bob', { by: 'son' })));
});

test('복용 기록: 문서 id·byUid·kind가 맞아야 한다', async () => {
  await createFamily();
  const a = db('alice');
  await assertFails(setDoc(doc(a, 'families', FID, 'logs', 'random'), doseLog('alice')));
  await assertFails(setDoc(doc(a, 'families', FID, 'logs', LOG_ID), doseLog('someoneElse')));
  await assertFails(setDoc(doc(a, 'families', FID, 'logs', LOG_ID), doseLog('alice', { kind: 'coffee' })));
  await assertFails(setDoc(doc(a, 'families', FID, 'logs', LOG_ID), doseLog('alice', { time: 'S:NOON' })));
});

test('(v0.4) 복약 시각 수정: 같은 가족은 at만 고칠 수 있고 다른 휴대폰에서 읽힌다', async () => {
  await createFamily();
  await seed(['families', FID, 'users', 'bob'], { meId: 'son', joinedAt: Timestamp.now(), code: CODE });
  const dayMs = 20427 * 86400000;
  await assertSucceeds(setDoc(doc(db('alice'), 'families', FID, 'logs', LOG_ID), doseLog('alice', { at: dayMs + 8 * 3600_000 })));
  // 아들 폰에서 엄마가 남긴 기록의 시각을 오후 9:36으로 고침
  const fixed = dayMs + (21 * 60 + 36) * 60_000;
  await assertSucceeds(updateDoc(doc(db('bob'), 'families', FID, 'logs', LOG_ID), { at: fixed }));
  const snap = await getDoc(doc(db('alice'), 'families', FID, 'logs', LOG_ID));
  if (snap.data().at !== fixed) throw new Error('고친 시각이 보여야 함');
  if (snap.data().by !== 'mom' || snap.data().byUid !== 'alice') throw new Error('기록한 사람은 그대로여야 함');
});

test('(v0.4) 복약 시각 수정: 다른 필드·이상한 시각·다른 가족은 거부', async () => {
  await createFamily();
  await seed(['families', FID, 'users', 'bob'], { meId: 'son', joinedAt: Timestamp.now(), code: CODE });
  await seed(['families', 'other', 'users', 'eve'], { meId: null, joinedAt: Timestamp.now(), code: '' });
  const dayMs = 20427 * 86400000;
  await assertSucceeds(setDoc(doc(db('alice'), 'families', FID, 'logs', LOG_ID), doseLog('alice', { at: dayMs })));
  const ref = (uid) => doc(db(uid), 'families', FID, 'logs', LOG_ID);
  await assertFails(updateDoc(ref('bob'), { at: dayMs + 60_000, by: 'son' }));      // 기록자 바꾸기
  await assertFails(updateDoc(ref('bob'), { byUid: 'bob' }));
  await assertFails(updateDoc(ref('bob'), { day: 20428 }));                           // 다른 날로 옮기기
  await assertFails(updateDoc(ref('bob'), { at: 'nine' }));                           // 숫자가 아님
  await assertFails(updateDoc(ref('bob'), { at: dayMs + 10 * 86400000 }));            // 열흘 뒤
  await assertFails(updateDoc(ref('bob'), { at: dayMs - 5 * 86400000 }));             // 닷새 전
  await assertFails(updateDoc(ref('bob'), { note: 'x' }));                            // 모르는 필드
  await assertFails(updateDoc(doc(db('eve'), 'families', FID, 'logs', LOG_ID), { at: dayMs + 60_000 }));
  await assertFails(updateDoc(doc(anon(), 'families', FID, 'logs', LOG_ID), { at: dayMs + 60_000 }));
  // 없는 기록은 update로 만들 수 없다
  await assertFails(updateDoc(doc(db('bob'), 'families', FID, 'logs', '20428_vit_S:MORNING'), { at: dayMs }));
});

// ---------- 초대 코드 ----------

test('초대 코드: 구성원만, 2시간 이내 만료로 만든다', async () => {
  await createFamily();
  await assertSucceeds(makeInvite());
  await assertFails(makeInvite('alice', 'DEF567', { expiresAt: inHours(3) }));
  await assertFails(makeInvite('alice', 'DEF567', { maxUses: 100 }));
  await assertFails(makeInvite('mallory', 'DEF567'));
  await assertFails(makeInvite('alice', 'abc123')); // 형식
});

test('같은 코드가 이미 있으면 덮어쓸 수 없다', async () => {
  await createFamily();
  await createFamily('eve', 'other');
  await makeInvite();
  await assertFails(setDoc(doc(db('eve'), 'invites', CODE), {
    familyId: 'other', createdBy: 'eve', createdAt: serverTimestamp(), expiresAt: inHours(1), uses: 0, maxUses: 10,
  }));
});

test('초대 코드 목록 조회는 안 되고, 시도 기록 없이 코드를 읽을 수 없다', async () => {
  await createFamily();
  await makeInvite();
  await assertFails(getDocs(collection(db('bob'), 'invites')));
  await assertFails(getDoc(doc(db('bob'), 'invites', CODE)));
  await attempt('bob', 'ZZZ999', 1);
  await assertFails(getDoc(doc(db('bob'), 'invites', CODE))); // 다른 코드를 적어 둠
  await attempt('bob', CODE, 2);
  await assertSucceeds(getDoc(doc(db('bob'), 'invites', CODE)));
});

test('코드로 참여하면 가족 데이터를 읽고 쓸 수 있고, 나가면 못 본다', async () => {
  await createFamily();
  await makeInvite();
  const b = db('bob');
  await assertFails(getDoc(doc(b, 'families', FID)));
  await attempt('bob', CODE, 1);
  await assertSucceeds(joinBatch('bob').commit());
  await assertSucceeds(getDoc(doc(b, 'families', FID)));
  await assertSucceeds(setDoc(doc(b, 'families', FID, 'logs', LOG_ID), doseLog('bob', { by: 'son' })));
  await assertSucceeds(deleteDoc(doc(b, 'families', FID, 'users', 'bob')));
  await assertFails(getDoc(doc(b, 'families', FID)));
});

test('참여할 때 사용 횟수를 올리지 않거나, 다른 가족 id로는 참여 못 한다', async () => {
  await createFamily();
  await createFamily('eve', 'other');
  await makeInvite();
  await attempt('bob', CODE, 1);
  await assertFails(setDoc(doc(db('bob'), 'families', FID, 'users', 'bob'), { meId: null, joinedAt: serverTimestamp(), code: CODE }));
  const d = db('bob');
  const bt = writeBatch(d);
  bt.set(doc(d, 'families', 'other', 'users', 'bob'), { meId: null, joinedAt: serverTimestamp(), code: CODE });
  bt.update(doc(d, 'invites', CODE), { uses: 1 });
  await assertFails(bt.commit());
  // 참여 없이 사용 횟수만 올리기도 안 됨
  await assertFails(updateDoc(doc(db('bob'), 'invites', CODE), { uses: 1 }));
});

test('만료된 코드·다 쓴 코드로는 참여 못 한다', async () => {
  await createFamily();
  await seed(['invites', CODE], { familyId: FID, createdBy: 'alice', createdAt: Timestamp.now(), expiresAt: Timestamp.fromMillis(Date.now() - 1000), uses: 0, maxUses: 10 });
  await attempt('bob', CODE, 1);
  await assertFails(joinBatch('bob').commit());
  await seed(['invites', 'FMMM22'], { familyId: FID, createdBy: 'alice', createdAt: Timestamp.now(), expiresAt: inHours(1), uses: 2, maxUses: 2 });
  await attempt('bob', 'FMMM22', 2);
  await assertFails(joinBatch('bob', 'FMMM22', 3).commit());
});

test('시도 횟수: 한 번에 1씩만, 한 시간에 10번까지, 한 시간 지나야 초기화', async () => {
  await assertFails(attempt('bob', CODE, 5)); // 처음은 1부터
  await assertSucceeds(attempt('bob', CODE, 1));
  await assertFails(attempt('bob', CODE, 3)); // 건너뛰기
  await assertFails(attempt('bob', CODE, 1)); // 바로 초기화
  for (let i = 2; i <= 10; i++) await assertSucceeds(attempt('bob', `ABC23${(i % 8) + 2}`, i));
  await assertFails(attempt('bob', CODE, 11));
  await assertFails(setDoc(doc(db('mallory'), 'joinAttempts', 'bob'), { code: CODE, count: 1, at: serverTimestamp() })); // 남의 시도 기록
  // 한 시간 지난 기록은 1로 다시 시작
  await seed(['joinAttempts', 'carol'], { code: CODE, count: 10, at: Timestamp.fromMillis(Date.now() - 2 * 3600_000) });
  await assertSucceeds(attempt('carol', CODE, 1));
});

test('알 수 없는 경로는 모두 거부', async () => {
  await assertFails(setDoc(doc(db('alice'), 'anything', 'x'), { a: 1 }));
  await assertFails(getDoc(doc(db('alice'), 'joinAttempts', 'bob')));
});

test('가족 두 기기에 같은 날의 음료 여러 잔이 보이고 시각만 수정할 수 있다', async () => {
  await createFamily();
  await seed(['families', FID, 'users', 'bob'], { meId: 'son' });
  const alice = db('alice');
  const bob = db('bob');
  const id = 'coffee_12345678-1234-1234-1234-123456789abc';
  const first = doc(alice, 'families', FID, 'logs', id);
  const second = doc(alice, 'families', FID, 'logs', id.replace(/c$/, 'd'));
  const other = doc(bob, 'families', FID, 'logs', id);
  const at = 20427 * 86400000 + 3600000;
  const coffee = { kind: 'coffee', day: 20427, memberId: 'son', type: '물', at, by: 'mom', byUid: 'alice' };
  const logs = query(collection(bob, 'families', FID, 'logs'), where('day', '>=', 20427));
  let unsubscribe;
  let timeout;
  const seen = new Promise((resolve, reject) => {
    timeout = setTimeout(() => reject(new Error('두 번째 기기에 음료 기록이 도착하지 않았어요')), 10000);
    unsubscribe = onSnapshot(logs, snapshot => {
      if (snapshot.size === 2) resolve();
    }, reject);
  });
  try {
    await assertSucceeds(setDoc(first, coffee));
    await assertSucceeds(setDoc(second, coffee));
    await seen;
    await assertFails(setDoc(doc(alice, 'families', FID, 'logs', 'arbitrary'), coffee));
    await assertFails(setDoc(doc(alice, 'families', FID, 'logs', id.replace(/c$/, 'e')), { ...coffee, type: '' }));
    await assertFails(setDoc(doc(alice, 'families', FID, 'logs', id.replace(/c$/, 'f')), { ...coffee, byUid: 'bob' }));
    await assertFails(getDoc(doc(db('mallory'), 'families', FID, 'logs', id)));
    await assertFails(updateDoc(other, { type: '라떼' }));
    await assertFails(updateDoc(other, { at: 0 }));
    await assertSucceeds(updateDoc(other, { at: at + 60000 }));
    await assertSucceeds(deleteDoc(other));
  } finally {
    unsubscribe?.();
    clearTimeout(timeout);
  }
});

test('(v0.9.3) 물 기록은 음료와 같은 문서 모양이라 규칙 변경 없이 실시간 공유·시각 수정·취소된다', async () => {
  await createFamily();
  await seed(['families', FID, 'users', 'bob'], { meId: 'son' });
  const alice = db('alice');
  const bob = db('bob');
  const waterId = 'coffee_aaaaaaaa-1234-1234-1234-123456789abc';
  const drinkId = 'coffee_bbbbbbbb-1234-1234-1234-123456789abc';
  const at = 20427 * 86400000 + 8 * 3600000;
  const water = { kind: 'coffee', day: 20427, memberId: 'son', type: '물', at, by: 'son', byUid: 'bob' };
  const choco = { ...water, type: '초코우유', at: at + 3600000 };
  const logs = query(collection(alice, 'families', FID, 'logs'), where('day', '>=', 20427));
  let unsubscribe;
  let timeout;
  const seen = new Promise((resolve, reject) => {
    timeout = setTimeout(() => reject(new Error('엄마 기기에 아들의 물 기록이 도착하지 않았어요')), 10000);
    unsubscribe = onSnapshot(logs, snapshot => {
      const types = snapshot.docs.map(d => d.data().type).sort();
      if (types.join() === ['물', '초코우유'].sort().join()) resolve();
    }, reject);
  });
  try {
    await assertSucceeds(setDoc(doc(bob, 'families', FID, 'logs', waterId), water));
    await assertSucceeds(setDoc(doc(bob, 'families', FID, 'logs', drinkId), choco));
    await seen;
    // 같은 잔을 다시 보내도(재전송) 덮어쓰기는 거부 — 먼저 도착한 기록이 남는다
    await assertFails(setDoc(doc(alice, 'families', FID, 'logs', waterId), { ...water, byUid: 'alice', by: 'mom' }));
    // 엄마 기기에서 아들의 물 시각만 고치고, 종류를 음료로 바꾸는 건 거부
    await assertSucceeds(updateDoc(doc(alice, 'families', FID, 'logs', waterId), { at: at + 300000 }));
    await assertFails(updateDoc(doc(alice, 'families', FID, 'logs', waterId), { type: '라떼' }));
    await assertSucceeds(deleteDoc(doc(bob, 'families', FID, 'logs', waterId)));
  } finally {
    unsubscribe?.();
    clearTimeout(timeout);
  }
});
