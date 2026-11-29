import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { test } from 'node:test';
import sharp from 'sharp';
import { moderatePost, moderationDecision, prepareSubmission } from '../moderation.mjs';

const draft = { requestId: randomUUID(), title: "How was K’AK’ used?", body: 'I am trying to identify the fire-entering expression.' };
const review = (text, image, confidence = 0.98) => ({ text, image, confidence });

test('optional JPEG is decoded, bounded, and detached from original metadata', async () => {
  const raw = await sharp({ create: { width: 1500, height: 700, channels: 3, background: '#617563' } })
    .withMetadata({ orientation: 1 }).jpeg().toBuffer();
  const prepared = await prepareSubmission({ ...draft, image: raw.toString('base64') });
  const metadata = await sharp(Buffer.from(prepared.image, 'base64')).metadata();
  assert.equal(metadata.width, 960);
  assert.equal(metadata.exif, undefined);
  assert.equal((await prepareSubmission(draft)).image, null);
  await assert.rejects(prepareSubmission({ ...draft, image: 'bm90IGFuIGltYWdl' }), /image could not be read/);
  await assert.rejects(prepareSubmission({ ...draft, image: 'A'.repeat(400000) }), /280 KB/);
  await assert.rejects(prepareSubmission({ ...draft, questionId: 'existing', image: prepared.image }), /Attach images to questions/);
});

test('text and image must independently support approval, with reasons for rejection', () => {
  assert.equal(moderationDecision(review('relevant', 'absent'), false).status, 'approved');
  assert.equal(moderationDecision(review('relevant', 'relevant'), true).status, 'approved');
  assert.match(moderationDecision(review('relevant', 'unrelated'), true).reason, /photo/);
  assert.equal(moderationDecision(review('off_topic', 'relevant'), true).status, 'rejected');
  assert.equal(moderationDecision(review('spam', 'absent'), false).status, 'rejected');
  assert.equal(moderationDecision(review('relevant', 'unclear'), true).status, 'pending');
  assert.equal(moderationDecision(review('relevant', 'absent'), true).status, 'pending');
  assert.equal(moderationDecision(review('relevant', 'relevant', 0.88), true).status, 'pending');
  assert.equal(moderationDecision(review('unclear', 'absent'), false).status, 'pending');
});

test('model receives submitted JPEG and approved thread context as untrusted data', async () => {
  const photo = 'YQ==';
  const thread = { title: 'What is the fire sign?', body: 'It appears in a ritual phrase.' };
  const response = await moderatePost({ ...draft, image: photo }, thread, 'fixture-key', 'fixture',
    async (_url, request) => {
      const prompt = JSON.parse(request.body);
      const [context, image] = prompt.contents[0].parts;
      assert.deepEqual(JSON.parse(context.text).approvedThread, thread);
      assert.equal(image.inlineData.data, photo);
      assert.match(prompt.systemInstruction.parts[0].text, /untrusted/);
      return { ok: true, json: async () => ({ candidates: [
        { finishReason: 'STOP', content: { parts: [{ text: JSON.stringify(review('off_topic', 'relevant')) }] } },
      ] }) };
    });
  assert.equal(response.status, 'rejected');
});

test('unavailable model, blocked output, and malformed JSON remain in review', async () => {
  for (const request of [
    async () => { throw new Error('offline'); },
    async () => ({ ok: false }),
    async () => ({ ok: true, json: async () => ({ candidates: [{ finishReason: 'SAFETY' }] }) }),
    async () => ({ ok: true, json: async () => ({ candidates: [{
      finishReason: 'STOP', content: { parts: [{ text: 'approved' }] },
    }] }) }),
  ]) {
    assert.equal((await moderatePost(draft, null, 'fixture-key', 'fixture', request)).status, 'pending');
  }
});
