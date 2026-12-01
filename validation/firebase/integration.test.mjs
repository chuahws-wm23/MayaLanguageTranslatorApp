import { test, before, after, afterEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { initializeApp, deleteApp } from 'firebase/app';
import { getAuth, connectAuthEmulator, createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut, sendPasswordResetEmail, confirmPasswordReset } from 'firebase/auth';
import { getFirestore, connectFirestoreEmulator, doc, documentId, setDoc, getDocFromServer, updateDoc, deleteDoc, collection, query, where, getDocsFromServer, getCountFromServer, increment, limit, orderBy, startAfter, runTransaction, serverTimestamp, writeBatch, terminate } from 'firebase/firestore';
const projectId = 'demo-maya-glyph-validation';
let env; const clients=[];
async function client(name) {
  const app=initializeApp({projectId,apiKey:'demo-key',appId:'demo-app'},name);
  const auth=getAuth(app); connectAuthEmulator(auth,'http://127.0.0.1:9099',{disableWarnings:true});
  const db=getFirestore(app); connectFirestoreEmulator(db,'127.0.0.1',8080);
  const c={app,auth,db};clients.push(c);return c;
}
before(async()=>{
  assert.equal(process.env.FIRESTORE_EMULATOR_HOST,'127.0.0.1:8080');
  assert.equal(process.env.FIREBASE_AUTH_EMULATOR_HOST,'127.0.0.1:9099');
  env=await initializeTestEnvironment({projectId,firestore:{host:'127.0.0.1',port:8080,rules:readFileSync(new URL('../../firestore.rules',import.meta.url),'utf8')}});
});
afterEach(async () => { await env.clearFirestore(); });
after(async()=>{for(const c of clients){await terminate(c.db);await deleteApp(c.app);}await env?.cleanup();});
test('real Auth emulator registration, login, password-reset code and new client persistence',async()=>{
  const a=await client('owner');const email='owner@example.test';const password='GlyphTest123!';
  const user=(await createUserWithEmailAndPassword(a.auth,email,password)).user;
  await setDoc(doc(a.db,'users',user.uid),{userId:user.uid,displayName:'Explorer',email,role:'user',accountStatus:'active'});
  await setDoc(doc(a.db,'translations','scan-1'),{userId:user.uid,glyphScanRecord:true,inputType:'IMAGE',createdAtMillis:1});
  await signOut(a.auth);await assert.rejects(signInWithEmailAndPassword(a.auth,email,'wrong-password'));
  await signInWithEmailAndPassword(a.auth,email,password);
  await sendPasswordResetEmail(a.auth,email);
  const codes=await (await fetch(`http://127.0.0.1:9099/emulator/v1/projects/${projectId}/oobCodes`)).json();
  const reset=codes.oobCodes.find(c=>c.email===email&&c.requestType==='PASSWORD_RESET');assert.ok(reset);
  await confirmPasswordReset(a.auth,reset.oobCode,'NewGlyphTest456!');await signOut(a.auth);
  await assert.rejects(signInWithEmailAndPassword(a.auth,email,password));
  const b=await client('second-device');await signInWithEmailAndPassword(b.auth,email,'NewGlyphTest456!');
  assert.equal((await getDocFromServer(doc(b.db,'translations','scan-1'))).data().userId,user.uid);
  await signOut(b.auth);await assertFails(getDocFromServer(doc(b.db,'translations','scan-1')));
});
test('Firestore ownership, favourites, dictionary permissions, and suspension',async()=>{
  const a=await client('regular');const owner=(await createUserWithEmailAndPassword(a.auth,'regular@example.test','GlyphTest123!')).user.uid;
  await setDoc(doc(a.db,'users',owner),{userId:owner,role:'user',accountStatus:'active'});
  await assertFails(updateDoc(doc(a.db,'users',owner),{role:'admin'}));
  const b=await client('other');const other=(await createUserWithEmailAndPassword(b.auth,'other@example.test','GlyphTest123!')).user.uid;
  await setDoc(doc(b.db,'users',other),{userId:other,role:'user',accountStatus:'active'});
  await setDoc(doc(a.db,'translations','owned-scan'),{userId:owner,glyphScanRecord:true});
  await assertFails(getDocFromServer(doc(b.db,'translations','owned-scan')));
  await assertFails(deleteDoc(doc(b.db,'translations','owned-scan')));
  await assertFails(getDocsFromServer(collection(a.db,'translations')));
  assert.equal((await getDocsFromServer(query(collection(a.db,'translations'),where('userId','==',owner)))).size,1);
  await setDoc(doc(a.db,'savedVocabulary','favourite'),{userId:owner,glyphScanRecord:true});
  await assertFails(getDocFromServer(doc(b.db,'savedVocabulary','favourite')));
  const ownHistory=query(collection(a.db,'translations'),where('userId','==',owner));
  assert.equal((await getCountFromServer(ownHistory)).data().count,1);
  await deleteDoc(doc(a.db,'translations','owned-scan'));
  assert.equal((await getCountFromServer(ownHistory)).data().count,0);
  await setDoc(doc(a.db,'savedVocabulary','favourite'),{userId:owner,glyphScanRecord:true});
  assert.equal((await getCountFromServer(query(collection(a.db,'savedVocabulary'),where('userId','==',owner)))).data().count,1);
  assert.ok((await getDocFromServer(doc(a.db,'savedVocabulary','favourite'))).exists());
  await assertFails(setDoc(doc(a.db,'feedback','feedback-check'),{userId:owner,rating:4,status:'pending'}));
  await assertFails(updateDoc(doc(a.db,'feedback','feedback-check'),{status:'reviewed'}));
  await assertFails(setDoc(doc(a.db,'dictionary','entry'),{mayaText:'test',englishText:'test'}));
  const admin=await client('admin');const adminId=(await createUserWithEmailAndPassword(admin.auth,'admin@example.test','GlyphTest123!')).user.uid;
  // Bootstrap is server-side only. The client is explicitly tested against self-promotion above.
  await env.withSecurityRulesDisabled(async ctx=>{await setDoc(doc(ctx.firestore(),'users',adminId),{userId:adminId,role:'admin',accountStatus:'active'});});
  await assertSucceeds(getDocsFromServer(collection(admin.db,'users')));
  await setDoc(doc(admin.db,'dictionary','entry'),{mayaText:'test',englishText:'test'});
  await updateDoc(doc(admin.db,'dictionary','entry'),{englishText:'edited'});
  assert.equal((await getDocFromServer(doc(a.db,'dictionary','entry'))).data().englishText,'edited');
  await deleteDoc(doc(admin.db,'dictionary','entry'));
  await updateDoc(doc(admin.db,'users',owner),{accountStatus:'suspended'});
  await assertFails(getDocFromServer(doc(a.db,'savedVocabulary','favourite')));
  await assertFails(setDoc(doc(a.db,'translations','suspended-write'),{userId:owner}));
  await updateDoc(doc(admin.db,'users',owner),{accountStatus:'active'});
  await assertSucceeds(deleteDoc(doc(a.db,'savedVocabulary','favourite')));
});


test('clearing glyph history leaves favourite copies and legacy translations', async () => {
  const a = await client('clear-history');
  const uid = (await createUserWithEmailAndPassword(a.auth, 'clear-history@example.test', 'GlyphTest123!')).user.uid;
  await setDoc(doc(a.db, 'users', uid), { userId: uid, role: 'user', accountStatus: 'active' });
  const value = { userId: uid, glyphScanRecord: true, glyphImageBase64: 'photo-preview',
    glyphCandidates: [{ reading: 'K’AK’', englishGloss: 'fire', referenceGraph: '122bv' }] };
  const scan = doc(a.db, 'translations', 'clear-test-scan');
  const unmatched = doc(a.db, 'translations', 'clear-test-unmatched');
  const text = doc(a.db, 'translations', 'clear-test-legacy');
  const favourite = doc(a.db, 'savedVocabulary', 'clear-test-star');
  await setDoc(scan, value);
  await setDoc(unmatched, { ...value, glyphCandidates: [] });
  await setDoc(text, { userId: uid, sourceText: 'water' });
  await setDoc(favourite, { ...value, glyphSourceScanId: scan.id });
  const scans = query(collection(a.db, 'translations'),
    where('userId', '==', uid), where('glyphScanRecord', '==', true));
  const selection = await getDocsFromServer(scans);
  assert.deepEqual(selection.docs.map(record => record.id).sort(), [scan.id, unmatched.id].sort());
  const batch = writeBatch(a.db);
  selection.docs.forEach(record => batch.delete(record.ref));
  await batch.commit();
  assert.equal((await getDocsFromServer(scans)).size, 0);
  assert.equal((await getDocFromServer(text)).data().sourceText, 'water');
  assert.equal((await getDocFromServer(favourite)).data().glyphCandidates[0].referenceGraph, '122bv');
});

test('scan owners can update damage labels and keep a saved copy in sync', async () => {
  const owner = await client('damage-owner');
  const outsider = await client('damage-outsider');
  const uid = (await createUserWithEmailAndPassword(owner.auth, 'damage-owner@example.test', 'GlyphTest123!')).user.uid;
  const other = (await createUserWithEmailAndPassword(outsider.auth, 'damage-outsider@example.test', 'GlyphTest123!')).user.uid;
  await setDoc(doc(owner.db, 'users', uid), { userId: uid, role: 'user', accountStatus: 'active' });
  await setDoc(doc(outsider.db, 'users', other), { userId: other, role: 'user', accountStatus: 'active' });

  const scan = doc(owner.db, 'translations', randomUUID());
  const favourite = doc(owner.db, 'savedVocabulary', uid + '_glyph_' + scan.id);
  const record = { userId: uid, glyphScanRecord: true, glyphRegionCount: 2, glyphCandidates: [{ twkmSign: 122 }] };
  await setDoc(scan, record);
  await runTransaction(owner.db, async transaction => {
    assert.equal((await transaction.get(scan)).exists(), true);
    assert.equal((await transaction.get(favourite)).exists(), false);
    transaction.update(scan, { glyphDamagedRegions: [2] });
  });
  await setDoc(favourite, { ...record, glyphSourceScanId: scan.id, glyphDamagedRegions: [2] });
  await runTransaction(owner.db, async transaction => {
    await transaction.get(scan);
    await transaction.get(favourite);
    transaction.update(scan, { glyphDamagedRegions: [1] });
    transaction.update(favourite, { glyphDamagedRegions: [1] });
  });
  assert.deepEqual((await getDocFromServer(scan)).data(), { ...record, glyphDamagedRegions: [1] });
  assert.deepEqual((await getDocFromServer(favourite)).data().glyphDamagedRegions, [1]);
  await assertFails(updateDoc(scan, { glyphDamagedRegions: [0] }));
  await assertFails(updateDoc(scan, { glyphDamagedRegions: [1, 1] }));
  await assertFails(updateDoc(scan, { glyphDamagedRegions: [1], glyphCandidates: [] }));
  await assertFails(updateDoc(doc(outsider.db, 'translations', scan.id), { glyphDamagedRegions: [] }));
  await assertFails(getDocFromServer(doc(outsider.db, 'savedVocabulary', favourite.id)));
});

test('forum activity counts a member’s published discussions across bounded pages', async () => {
  const a = await client('activity-posts');
  const uid = (await createUserWithEmailAndPassword(a.auth, 'activity-posts@example.test', 'GlyphTest123!')).user.uid;
  const name = 'Glyph reader';
  await setDoc(doc(a.db, 'users', uid), { userId: uid, displayName: name, role: 'user', accountStatus: 'active' });
  const questions = collection(a.db, 'communityQuestions');
  const page = query(questions, where('authorId', '==', uid), orderBy(documentId()), limit(20));
  assert.equal((await getCountFromServer(page)).data().count, 0);

  const ids = Array.from({ length: 22 }, () => randomUUID());
  for (let start = 0; start < ids.length; start += 8) {
    const batch = writeBatch(a.db);
    for (const id of ids.slice(start, start + 8)) {
      batch.set(doc(questions, id), {
        authorId: uid, authorName: name, body: 'Can someone identify this glyph?',
        title: 'Glyph identification', hasImage: false, createdAt: serverTimestamp(),
      });
    }
    await batch.commit();
    if (start === 0) assert.equal((await getCountFromServer(page)).data().count, 8);
  }
  await setDoc(doc(a.db, 'communityQuestions', ids[0], 'replies', randomUUID()), {
    authorId: uid, authorName: name, body: 'Here is another possible reading.', createdAt: serverTimestamp(),
  });
  assert.equal((await getCountFromServer(page)).data().count, 20);
  const first = await getDocsFromServer(page);
  const second = await getDocsFromServer(query(page, startAfter(first.docs.at(-1))));
  assert.equal(second.size, 2);
  assert.deepEqual([...first.docs, ...second.docs].map(post => post.id).sort(), ids.sort());
});

test('signed-in members post with optional photos and replies immediately', async () => {
  const author = await client('community-author');
  const reader = await client('community-reader');
  const authorId = (await createUserWithEmailAndPassword(author.auth, 'community-author@example.test', 'GlyphTest123!')).user.uid;
  const readerId = (await createUserWithEmailAndPassword(reader.auth, 'community-reader@example.test', 'GlyphTest123!')).user.uid;
  const profile = (userId, displayName) => ({ userId, displayName, role: 'user', accountStatus: 'active' });
  await setDoc(doc(author.db, 'users', authorId), profile(authorId, 'Maya Reader'));
  await setDoc(doc(reader.db, 'users', readerId), profile(readerId, 'Glyph Scholar'));

  const questionId = randomUUID();
  const image = '/9j/4AAQSkZJRg==';
  const post = { authorId, authorName: 'Maya Reader', body: 'Where does this reading appear?',
    title: 'How was the fire glyph used?', hasImage: false, createdAt: serverTimestamp() };
  const question = (db, id = questionId) => doc(db, 'communityQuestions', id);
  const photo = (db, id = questionId) => doc(db, 'communityQuestionImages', id);
  const feed = (db) => query(collection(db, 'communityQuestions'), orderBy('createdAt', 'desc'), limit(20));
  const replies = (db) => query(collection(db, 'communityQuestions', questionId, 'replies'), orderBy('createdAt', 'desc'), limit(20));

  await assertFails(setDoc(question(author.db), { ...post, authorId: readerId }));
  await assertFails(setDoc(question(author.db), { ...post, authorName: 'Glyph Scholar' }));
  await assertFails(setDoc(question(author.db), { ...post, body: '   ' }));
  await assertFails(setDoc(question(author.db), { ...post, title: 'a'.repeat(121) }));
  await assertFails(setDoc(photo(author.db), { jpeg: image }));
  await assertFails(setDoc(question(author.db), { ...post, hasImage: true }));

  function questionWithPhoto(jpeg) {
    const batch = writeBatch(author.db);
    batch.set(question(author.db), { ...post, hasImage: true });
    batch.set(photo(author.db), { jpeg });
    return batch.commit();
  }
  await assertFails(questionWithPhoto('not-a-jpeg'));
  await assertFails(questionWithPhoto('/9j/' + 'a'.repeat(373336)));
  await assertSucceeds(questionWithPhoto(image));
  await assertSucceeds(setDoc(question(author.db, randomUUID()), post));
  assert.equal((await getDocsFromServer(feed(reader.db))).size, 2);
  assert.equal((await getDocFromServer(photo(reader.db))).data().jpeg, image);
  const like = (db, uid = readerId, id = questionId) => doc(db, 'communityQuestions', id, 'likes', uid);
  const setLike = (member, uid, liked) => runTransaction(member.db, async transaction => {
    const target = like(member.db, uid);
    const thread = question(member.db);
    await transaction.get(thread);
    if ((await transaction.get(target)).exists() === liked) return;
    if (liked) transaction.set(target, { createdAt: serverTimestamp() });
    else transaction.delete(target);
    transaction.update(thread, { likeCount: increment(liked ? 1 : -1) });
  });
  assert.equal((await getDocFromServer(like(reader.db))).exists(), false);
  await assertFails(setLike(reader, authorId, true));
  await assertFails(setDoc(like(reader.db, readerId, randomUUID()), { createdAt: serverTimestamp() }));
  await assertFails(setDoc(like(reader.db), { createdAt: serverTimestamp() }));
  await assertFails(updateDoc(question(reader.db), { likeCount: 100 }));
  await Promise.all([setLike(reader, readerId, true), setLike(author, authorId, true)]);
  await setLike(reader, readerId, true);
  assert.equal((await getDocFromServer(like(reader.db))).exists(), true);
  assert.equal((await getDocFromServer(question(reader.db))).data().likeCount, 2);
  await assertFails(getDocFromServer(like(author.db)));
  await assertFails(deleteDoc(like(author.db)));
  await assertFails(deleteDoc(like(reader.db)));
  await assertFails(getDocsFromServer(collection(reader.db, 'communityQuestions', questionId, 'likes')));
  await setLike(reader, readerId, false);
  assert.equal((await getDocFromServer(like(reader.db))).exists(), false);
  assert.equal((await getDocFromServer(like(author.db, authorId))).exists(), true);
  assert.equal((await getDocFromServer(question(reader.db))).data().likeCount, 1);
  await setLike(reader, readerId, true);


  const reply = { authorId: readerId, authorName: 'Glyph Scholar', body: 'Compare the glyph in this inscription.', createdAt: serverTimestamp() };
  const replyPath = (db, id = questionId, replyId = randomUUID()) => doc(db, 'communityQuestions', id, 'replies', replyId);
  const postedReply = replyPath(reader.db);
  await assertSucceeds(setDoc(postedReply, reply));
  assert.equal((await getDocsFromServer(replies(author.db))).docs[0].data().body, reply.body);
  await assertFails(deleteDoc(doc(author.db, postedReply.path)));
  await assertFails(updateDoc(question(author.db), { body: 'Changed' }));
  await assertFails(deleteDoc(photo(author.db)));
  await assertFails(getDocsFromServer(collection(reader.db, 'communityQuestions')));

  function removeThread(db) {
    const batch = writeBatch(db);
    batch.delete(question(db));
    batch.delete(photo(db));
    batch.set(doc(db, 'communityQuestionRemovals', questionId), { removedAt: serverTimestamp() });
    return batch.commit();
  }
  await assertFails(removeThread(reader.db));
  await assertSucceeds(removeThread(author.db));
  assert.equal((await getDocFromServer(question(reader.db))).exists(), false);
  await assertFails(getDocFromServer(photo(reader.db)));
  await assertFails(getDocFromServer(like(reader.db)));
  await assertFails(getDocsFromServer(replies(reader.db)));
  await assertFails(setDoc(replyPath(reader.db), reply));
  await assertFails(setDoc(question(author.db), post));

  await signOut(reader.auth);
  await assertFails(getDocsFromServer(feed(reader.db)));
  await assertFails(setDoc(question(reader.db, randomUUID()), post));
  await env.withSecurityRulesDisabled(async ctx =>
    updateDoc(doc(ctx.firestore(), 'users', authorId), { accountStatus: 'suspended' }));
  await assertFails(setDoc(question(author.db, randomUUID()), post));
});
