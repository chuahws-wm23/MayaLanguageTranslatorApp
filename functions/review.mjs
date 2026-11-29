import { createHash } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import { applicationDefault, initializeApp } from 'firebase-admin/app';
import { FieldValue, getFirestore } from 'firebase-admin/firestore';
import { resolveSubmission, submissionRefs } from './submissions.mjs';

const [projectId, command, id, extra] = process.argv.slice(2);
if (!projectId || !['list', 'show', 'approve', 'reject', 'queue-legacy'].includes(command) ||
    (!['list', 'queue-legacy'].includes(command) && !id)) {
  console.error('Usage: npm run review -- PROJECT_ID list | show ID [image.jpg] | approve ID | reject ID "reason" | queue-legacy');
  process.exit(2);
}
initializeApp({ projectId, credential: applicationDefault() });
const db = getFirestore();
const queue = db.collection('communityModerationPayloads');

if (command === 'list') {
  const items = await queue.where('status', '==', 'pending').limit(100).get();
  for (const item of items.docs) {
    console.log(JSON.stringify({ id: item.id, title: item.get('title'),
      questionId: item.get('questionId'), reason: item.get('reason') }));
  }
} else if (command === 'queue-legacy') {
  const questions = db.collection('communityQuestions');
  let count = 0;
  for await (const question of questions.stream()) {
    count += await queueLegacy(question, null);
    for await (const reply of question.ref.collection('replies').stream()) {
      count += await queueLegacy(reply, question.id);
    }
  }
  console.log(`Queued ${count} legacy posts. Review each question before its replies.`);
} else {
  const submission = await queue.doc(id).get();
  if (!submission.exists) throw new Error('Submission not found.');
  const { authorId, authorName, questionId, title, body, image, status } = submission.data();
  if (command === 'show') {
    const thread = questionId
      ? (await db.collection('communityQuestions').doc(questionId).get()).data()
      : null;
    if (image && extra) await writeFile(extra, Buffer.from(image, 'base64'), { flag: 'wx', mode: 0o600 });
    console.log(JSON.stringify({ authorId, authorName, questionId, title, body, hasImage: Boolean(image),
      thread: thread && { title: thread.title, body: thread.body }, status }, null, 2));
  } else {
    if (status !== 'pending') throw new Error('This submission has already been decided.');
    if (command === 'approve' && questionId &&
        (await db.collection('communityQuestions').doc(questionId).get()).get('moderationStatus') !== 'approved') {
      throw new Error('Approve the parent question first.');
    }
    if (command === 'reject' && (!extra?.trim() || extra.length > 240)) {
      throw new Error('Give a specific rejection reason of up to 240 characters.');
    }
    const decision = command === 'approve'
      ? { status: 'approved', reason: 'Published after review.' }
      : { status: 'rejected', reason: extra.trim() };
    console.log(await resolveSubmission(db, id, decision));
  }
}

async function queueLegacy(snapshot, questionId) {
  const post = snapshot.data();
  if (post.moderationStatus || !post.authorId || typeof post.body !== 'string') return 0;
  const legacyId = snapshot.id;
  const id = createHash('sha256').update(snapshot.ref.path).digest('hex');
  const { payload, receipt } = submissionRefs(db, post.authorId, id);
  return db.runTransaction(async tx => {
    if ((await tx.get(payload)).exists) return 0;
    const title = questionId ? null : post.title ?? 'Community question';
    const createdAt = post.createdAt ?? FieldValue.serverTimestamp();
    tx.create(payload, {
      authorId: post.authorId, authorName: post.authorName ?? 'Community member', title, body: post.body,
      questionId, createdAt, legacyId, image: null, status: 'pending', reason: 'Legacy post awaiting review.',
    });
    tx.create(receipt, { status: 'pending', reason: 'Legacy post awaiting review.',
      kind: questionId ? 'reply' : 'question', title: title ?? post.body.slice(0, 90), questionId, createdAt });
    return 1;
  });
}
