import { initializeApp } from 'firebase-admin/app';
import { getFirestore } from 'firebase-admin/firestore';
import { defineSecret, defineString } from 'firebase-functions/params';
import { HttpsError, onCall } from 'firebase-functions/v2/https';
import { moderatePost, prepareSubmission, SubmissionError } from './moderation.mjs';
import { acceptSubmission } from './submissions.mjs';

initializeApp();
const apiKey = defineSecret('GEMINI_API_KEY');
const model = defineString('MAYA_MODERATION_MODEL', { default: 'gemini-2.5-flash' });

export const submitCommunityPost = onCall({
  region: 'us-central1', secrets: [apiKey], timeoutSeconds: 45, maxInstances: 5,
}, async request => {
  const uid = request.auth?.uid;
  if (!uid) throw new HttpsError('unauthenticated', 'Sign in and try again.');
  try {
    const draft = await prepareSubmission(request.data);
    return await acceptSubmission(getFirestore(), uid, draft,
      (post, thread) => moderatePost(post, thread, apiKey.value(), model.value()));
  } catch (error) {
    if (error instanceof SubmissionError) throw new HttpsError(error.code, error.message);
    console.error('Forum submission service failed', error?.code ?? error?.name);
    throw new HttpsError('internal', 'We could not submit your post right now. Try again.');
  }
});
