import { createHash } from 'node:crypto';
import { FieldValue } from 'firebase-admin/firestore';
import { SubmissionError } from './moderation.mjs';

export function submissionRefs(db, userId, id) {
  return {
    receipt: db.collection('communitySubmissions').doc(userId).collection('items').doc(id),
    payload: db.collection('communityModerationPayloads').doc(id),
  };
}

function result(fields) {
  return { status: fields.status, reason: fields.reason, postId: fields.postId ?? null };
}

export async function acceptSubmission(db, userId, draft, moderate) {
  const id = createHash('sha256').update(userId).update(':').update(draft.requestId).digest('hex');
  const { receipt, payload } = submissionRefs(db, userId, id);
  const user = db.collection('users').doc(userId);
  const parent = draft.questionId && db.collection('communityQuestions').doc(draft.questionId);
  const rate = db.collection('communitySubmissionLimits').doc(userId);
  const fingerprint = createHash('sha256')
    .update(JSON.stringify([draft.questionId, draft.title, draft.body, draft.image])).digest('hex');
  const claim = await db.runTransaction(async tx => {
    const [profile, previous, quota, question] = await Promise.all([
      tx.get(user), tx.get(receipt), tx.get(rate), parent && tx.get(parent),
    ]);
    if (!profile.exists || profile.get('accountStatus') === 'suspended') {
      throw new SubmissionError('permission-denied', 'This account cannot submit a forum post.');
    }
    if (previous.exists) return { previous: result(previous.data()) };
    if (parent && question?.get('moderationStatus') !== 'approved') {
      throw new SubmissionError('not-found', 'This thread is no longer available.');
    }
    const now = Date.now();
    const last = quota.get('started') ?? 0;
    const sameWindow = now - last < 60_000;
    const count = sameWindow ? (quota.get('count') ?? 0) : 0;
    if (count >= 8) throw new SubmissionError('resource-exhausted', 'Wait a minute before submitting again.');
    const recent = (quota.get('recent') ?? []).filter(item => now - item.at < 10 * 60_000);
    if (recent.some(item => item.fingerprint === fingerprint)) {
      throw new SubmissionError('already-exists', 'You recently submitted this same post. Check My submissions.');
    }
    const name = profile.get('displayName');
    const authorName = typeof name === 'string' && /^[^\r\n@]{1,80}$/.test(name) && name.trim()
      ? name : 'Community member';
    tx.set(rate, { started: sameWindow ? last : now, count: count + 1,
      recent: [...recent.slice(-19), { fingerprint, at: now }] });
    tx.create(receipt, {
      status: 'pending', reason: 'Submitted for moderation.', kind: parent ? 'reply' : 'question',
      title: draft.title ?? draft.body.slice(0, 90), questionId: draft.questionId, createdAt: FieldValue.serverTimestamp(),
    });
    tx.create(payload, {
      authorId: userId, authorName, questionId: draft.questionId, title: draft.title, body: draft.body,
      image: draft.image, status: 'pending', createdAt: FieldValue.serverTimestamp(),
    });
    return { thread: question ? { title: question.get('title'), body: question.get('body') } : null };
  });
  if (claim.previous) return claim.previous;
  return resolveSubmission(db, id, await moderate(draft, claim.thread));
}

export async function resolveSubmission(db, id, decision) {
  const payload = db.collection('communityModerationPayloads').doc(id);
  return db.runTransaction(async tx => {
    const snapshot = await tx.get(payload);
    if (!snapshot.exists) throw new SubmissionError('not-found', 'Submission not found.');
    const post = snapshot.data();
    const { receipt } = submissionRefs(db, post.authorId, id);
    const stored = await tx.get(receipt);
    if (stored.get('status') !== 'pending') return result(stored.data());
    let status = decision.status;
    let reason = decision.reason;
    const root = db.collection('communityQuestions');
    const parent = post.questionId && root.doc(post.questionId);
    const postId = post.legacyId ?? id;
    const target = parent ? parent.collection('replies').doc(postId) : root.doc(postId);
    if (status === 'approved') {
      const account = await tx.get(db.collection('users').doc(post.authorId));
      const thread = parent && await tx.get(parent);
      if (!account.exists || account.get('accountStatus') === 'suspended' ||
          (parent && thread.get('moderationStatus') !== 'approved')) {
        status = 'rejected';
        reason = 'The account or discussion is no longer available.';
      } else if (post.legacyId && !(await tx.get(target)).exists) {
        status = 'rejected';
        reason = 'This post was removed before review.';
      }
    }
    if (status === 'approved') {
      const common = {
        authorId: post.authorId, authorName: post.authorName, body: post.body,
        createdAt: post.createdAt ?? FieldValue.serverTimestamp(), moderationStatus: 'approved',
      };
      tx.set(target, parent ? common : { ...common, title: post.title, hasImage: Boolean(post.image) });
      if (post.image) tx.set(db.collection('communityQuestionImages').doc(postId), { jpeg: post.image });
    }
    const outcome = { status, reason, postId: status === 'approved' ? postId : null };
    tx.update(receipt, outcome);
    if (status === 'pending') tx.update(payload, { reason });
    else tx.update(payload, { status, reason, image: FieldValue.delete(), body: FieldValue.delete() });
    return result(outcome);
  });
}
