import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { initializeApp, deleteApp } from 'firebase/app';
import { getAuth, connectAuthEmulator, createUserWithEmailAndPassword, signInWithEmailAndPassword, signOut, sendPasswordResetEmail, confirmPasswordReset } from 'firebase/auth';
import { getFirestore, connectFirestoreEmulator, doc, setDoc, getDocFromServer, updateDoc, deleteDoc, collection, query, where, getDocsFromServer, getCountFromServer, limit, orderBy, runTransaction, serverTimestamp, startAfter, terminate } from 'firebase/firestore';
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
test('Firestore ownership, favourites, feedback, admin CRUD, and suspension',async()=>{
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
  await setDoc(doc(a.db,'feedback','feedback-check'),{userId:owner,rating:4,status:'pending'});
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
  await updateDoc(doc(admin.db,'feedback','feedback-check'),{status:'reviewed',reviewedAtMillis:1});
  assert.equal((await getDocFromServer(doc(a.db,'feedback','feedback-check'))).data().status,'reviewed');
  await updateDoc(doc(admin.db,'users',owner),{accountStatus:'suspended'});
  await assertFails(getDocFromServer(doc(a.db,'savedVocabulary','favourite')));
  await assertFails(setDoc(doc(a.db,'translations','suspended-write'),{userId:owner}));
  await updateDoc(doc(admin.db,'users',owner),{accountStatus:'active'});
  await assertSucceeds(deleteDoc(doc(a.db,'savedVocabulary','favourite')));
});

test('community questions and replies persist across accounts with bounded reads and ownership', async () => {
  const author = await client('community-author');
  const reader = await client('community-reader');
  const moderator = await client('community-admin');
  const password = 'GlyphTest123!';
  const authorEmail = 'community-author@example.test';
  const authorId = (await createUserWithEmailAndPassword(author.auth, authorEmail, password)).user.uid;
  const readerId = (await createUserWithEmailAndPassword(reader.auth, 'community-reader@example.test', password)).user.uid;
  const moderatorId = (await createUserWithEmailAndPassword(moderator.auth, 'community-admin@example.test', password)).user.uid;
  const profile = (userId, displayName, role = 'user') => ({ userId, displayName, role, accountStatus: 'active' });
  await setDoc(doc(author.db, 'users', authorId), profile(authorId, 'Maya Reader'));
  await setDoc(doc(reader.db, 'users', readerId), profile(readerId, 'Glyph Scholar'));
  await env.withSecurityRulesDisabled(ctx =>
    setDoc(doc(ctx.firestore(), 'users', moderatorId), profile(moderatorId, 'Moderator', 'admin')));

  const question = (database, id = 'fire-sign') => doc(database, 'communityQuestions', id);
  const reply = (database, id = 'fire-answer') => doc(question(database), 'replies', id);
  const post = (authorId, authorName, body) => ({ authorId, authorName, body, createdAt: serverTimestamp() });
  const questionData = () => ({
    ...post(authorId, 'Maya Reader', 'Where does this reading appear?'),
    title: 'How was the fire glyph used?',
  });

  await assertFails(setDoc(question(reader.db, 'forged'), questionData()));
  await assertFails(setDoc(question(author.db, 'email'), { ...questionData(), email: authorEmail }));
  await assertFails(setDoc(question(author.db, 'invalid-title'), { ...questionData(), title: '  ' }));
  await assertFails(setDoc(question(author.db, 'long-body'), { ...questionData(), body: 'a'.repeat(2001) }));
  await assertFails(setDoc(question(author.db, 'wrong-name'), { ...questionData(), authorName: 'Glyph Scholar' }));
  await assertSucceeds(runTransaction(author.db, async transaction => transaction.set(question(author.db), questionData())));
  await assertSucceeds(setDoc(question(author.db, 'another-question'), { ...questionData(), title: 'Another glyph' }));
  await signOut(author.auth);

  await assertFails(getDocFromServer(question(author.db)));
  const feed = collection(reader.db, 'communityQuestions');
  await assertFails(getDocsFromServer(feed));
  await assertFails(getDocsFromServer(query(feed, orderBy('createdAt', 'desc'), limit(21))));
  const first = (await getDocsFromServer(query(feed, orderBy('createdAt', 'desc'), limit(1)))).docs[0];
  const second = (await getDocsFromServer(query(feed, orderBy('createdAt', 'desc'), startAfter(first), limit(1)))).docs[0];
  assert.notEqual(first.id, second.id);
  assert.equal((await getDocFromServer(question(reader.db))).data().title, 'How was the fire glyph used?');
  await assertSucceeds(runTransaction(reader.db, async transaction =>
    transaction.set(reply(reader.db), post(readerId, 'Glyph Scholar', 'Check the fire-entering phrase.'))));
  await assertFails(updateDoc(question(reader.db), { body: 'Rewritten' }));
  await assertFails(deleteDoc(question(reader.db)));

  await signInWithEmailAndPassword(author.auth, authorEmail, password);
  const replies = query(collection(question(author.db), 'replies'), orderBy('createdAt', 'desc'), limit(20));
  assert.equal((await getDocsFromServer(replies)).docs[0].data().body, 'Check the fire-entering phrase.');
  await assertFails(deleteDoc(reply(author.db)));
  await updateDoc(doc(moderator.db, 'users', readerId), { accountStatus: 'suspended' });
  await assertFails(getDocsFromServer(query(feed, orderBy('createdAt', 'desc'), limit(20))));
  await assertFails(setDoc(reply(reader.db, 'suspended-reply'), post(readerId, 'Glyph Scholar', 'Another answer.')));
  await assertSucceeds(deleteDoc(question(moderator.db)));
  await assertFails(getDocsFromServer(replies));
  await assertFails(setDoc(reply(author.db, 'orphaned-reply'), post(authorId, 'Maya Reader', 'Closed thread.')));
});
