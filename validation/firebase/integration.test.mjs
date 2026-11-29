import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { createRequire } from 'node:module';
const adminRequire = createRequire(new URL('../../functions/package.json', import.meta.url));
const { initializeApp: initializeAdmin, deleteApp: deleteAdmin } = adminRequire('firebase-admin/app');
const { getFirestore: adminFirestore } = adminRequire('firebase-admin/firestore');
import { acceptSubmission, resolveSubmission } from '../../functions/submissions.mjs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { initializeApp, deleteApp } from 'firebase/app';
import { getAuth, connectAuthEmulator, createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut, sendPasswordResetEmail, confirmPasswordReset } from 'firebase/auth';
import { getFirestore, connectFirestoreEmulator, doc, setDoc, getDocFromServer, updateDoc, deleteDoc, collection, query, where, getDocsFromServer, getCountFromServer, limit, orderBy, writeBatch, terminate } from 'firebase/firestore';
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


test('forum publishes only reviewed posts and protects the images and submission receipts', async () => {
  const author = await client('community-author');
  const reader = await client('community-reader');
  const backend = initializeAdmin({ projectId }, 'moderation-backend');
  const admin = adminFirestore(backend);
  const password = 'GlyphTest123!';
  const authorEmail = 'community-author@example.test';
  try {
    const authorId = (await createUserWithEmailAndPassword(author.auth, authorEmail, password)).user.uid;
    const readerId = (await createUserWithEmailAndPassword(reader.auth, 'community-reader@example.test', password)).user.uid;
    const profile = (userId, displayName) => ({ userId, displayName, role: 'user', accountStatus: 'active' });
    await setDoc(doc(author.db, 'users', authorId), profile(authorId, 'Maya Reader'));
    await setDoc(doc(reader.db, 'users', readerId), profile(readerId, 'Glyph Scholar'));

    const draft = { requestId: randomUUID(), title: 'How was the fire glyph used?',
      body: 'Where does this reading appear?', image: 'private-photo-fixture', questionId: null };
    const decision = (status, reason) => () => ({ status, reason });
    const questions = collection(reader.db, 'communityQuestions');
    const feed = query(questions, where('moderationStatus', '==', 'approved'), orderBy('createdAt', 'desc'), limit(20));
    await assertFails(setDoc(doc(author.db, 'communityQuestions', 'forged'), { ...draft, moderationStatus: 'approved' }));
    await assertFails(getDocsFromServer(questions));
    await admin.collection('communityQuestions').doc('legacy').set({ title: 'Legacy', body: 'Unreviewed', createdAt: new Date() });
    await assertFails(getDocFromServer(doc(reader.db, 'communityQuestions', 'legacy')));

    const rejected = await acceptSubmission(admin, authorId, { ...draft, requestId: randomUUID(), body: 'An unrelated upload.' },
      decision('rejected', 'The photo does not show relevant writing.'));
    assert.equal(rejected.status, 'rejected');
    assert.equal((await getDocsFromServer(feed)).size, 0);

    const pending = await acceptSubmission(admin, authorId, draft, decision('pending', 'A reviewer will check the image.'));
    assert.equal(pending.status, 'pending');
    const queue = await admin.collection('communityModerationPayloads').where('status', '==', 'pending').get();
    assert.equal(queue.size, 1);
    const submissionId = queue.docs[0].id;
    await assertFails(getDocFromServer(doc(author.db, 'communityModerationPayloads', submissionId)));
    const receipt = database => doc(database, 'communitySubmissions', authorId, 'items', submissionId);
    assert.equal((await getDocFromServer(receipt(author.db))).data().status, 'pending');
    await assertFails(getDocFromServer(receipt(reader.db)));
    await assertFails(setDoc(receipt(author.db), { status: 'approved' }));
    await assertFails(getDocFromServer(doc(reader.db, 'communityQuestionImages', submissionId)));
    const duplicate = await acceptSubmission(admin, authorId, draft, () => { throw new Error('duplicate moderation'); });
    assert.equal(duplicate.status, 'pending');
    await assert.rejects(acceptSubmission(admin, authorId, { ...draft, requestId: randomUUID() },
      decision('approved', 'Should not publish')), /recently submitted/);

    await resolveSubmission(admin, submissionId, { status: 'approved', reason: 'Published after review.' });
    assert.equal((await getDocsFromServer(feed)).docs[0].data().title, draft.title);
    const photo = doc(reader.db, 'communityQuestionImages', submissionId);
    assert.equal((await getDocFromServer(photo)).data().jpeg, draft.image);
    assert.equal((await getDocFromServer(receipt(author.db))).data().status, 'approved');
    await signOut(author.auth);
    await assertFails(getDocFromServer(receipt(author.db)));

    const reply = { requestId: randomUUID(), title: null, questionId: submissionId, image: null, body: 'Check the fire-entering phrase.' };
    await assertFails(setDoc(doc(reader.db, 'communityQuestions', submissionId, 'replies', 'unmoderated'), { body: reply.body,
      moderationStatus: 'approved' }));
    await acceptSubmission(admin, readerId, reply, (post, thread) => {
      assert.equal(thread.title, draft.title);
      return { status: 'approved', reason: 'Published to the forum.' };
    });
    await signInWithEmailAndPassword(author.auth, authorEmail, password);
    const replies = query(collection(author.db, 'communityQuestions', submissionId, 'replies'),
      where('moderationStatus', '==', 'approved'), orderBy('createdAt', 'desc'), limit(20));
    assert.equal((await getDocsFromServer(replies)).docs[0].data().body, reply.body);
    await assertFails(deleteDoc(doc(reader.db, 'communityQuestions', submissionId)));
    const removal = writeBatch(author.db);
    removal.delete(doc(author.db, 'communityQuestions', submissionId));
    removal.delete(doc(author.db, 'communityQuestionImages', submissionId));
    await removal.commit();
    assert.equal((await admin.collection('communityQuestionImages').doc(submissionId).get()).exists, false);
    await assertFails(getDocFromServer(photo));
    await assertFails(getDocsFromServer(replies));
    await assert.rejects(acceptSubmission(admin, readerId, { ...reply, requestId: randomUUID() }, decision('approved', 'Okay')),
      /no longer available/);

    const legacy = admin.collection('communityQuestions').doc('legacy');
    const legacyDraft = { ...draft, title: 'Legacy glyph question', image: null, legacyId: 'legacy', authorId, status: 'pending' };
    await admin.collection('communityModerationPayloads').doc('legacy-review').set(legacyDraft);
    await admin.collection('communitySubmissions').doc(authorId).collection('items').doc('legacy-review').set({ status: 'pending' });
    await legacy.update({ authorId });
    await deleteDoc(doc(author.db, 'communityQuestions', 'legacy'));
    const removed = await resolveSubmission(admin, 'legacy-review', { status: 'approved', reason: 'Valid question.' });
    assert.equal(removed.status, 'rejected');
    assert.equal((await legacy.get()).exists, false);
  } finally {
    await deleteAdmin(backend);
  }
});
