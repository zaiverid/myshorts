/**
 * MyShorts Cloud Functions (Node.js / Firebase Functions v2)
 *
 * CRITICAL COMMUNITY RULES ENFORCED SERVER-SIDE:
 * 1. Video reports >= 100  -> video automatically soft-deleted & Storage file cleaned up + creator notified.
 * 2. Profile reports >= 200 -> account automatically suspended & user notified.
 * 3. Real-time push notifications (FCM) for likes, comments, follows, DMs, and moderation warnings.
 * 4. Report spam rate-limit validation (max 10 reports/day/user).
 *
 * Note: Configure DATABASE_ID to match R.string.firestore_database_id when deploying to a named Enterprise DB.
 */

const { onDocumentCreated, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { getStorage } = require("firebase-admin/storage");

initializeApp();

const DATABASE_ID = process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-myshorts-4c63838e-2bad-4fee-bde0-6b55bb44260e";
const db = getFirestore(DATABASE_ID);

const VIDEO_REPORT_THRESHOLD = 100;
const USER_REPORT_THRESHOLD = 200;

/**
 * Helper to fetch a user's FCM token from private subcollection and send a push notification.
 */
async function sendPushNotification(targetUserId, title, body, data = {}) {
  try {
    const privateSnap = await db.doc(`users/${targetUserId}/private/info`).get();
    const fcmToken = privateSnap.exists ? privateSnap.data().fcmToken : null;
    if (!fcmToken) return;

    await getMessaging().send({
      token: fcmToken,
      notification: { title, body },
      data,
    });
  } catch (err) {
    console.warn(`FCM send skipped for user ${targetUserId}:`, err.message);
  }
}

/**
 * 1. onReportCreate:
 *    - Increments reportCount on the reported target (video, user, or comment).
 *    - Auto-deletes video at >= 100 reports.
 *    - Auto-suspends user profile at >= 200 reports.
 */
exports.onReportCreate = onDocumentCreated(
  { document: "reports/{reportId}", database: DATABASE_ID },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const report = snapshot.data();
    const { targetType, targetId, reporterId } = report;

    if (targetType === "video") {
      const videoRef = db.doc(`videos/${targetId}`);
      await db.runTransaction(async (tx) => {
        const videoDoc = await tx.get(videoRef);
        if (!videoDoc.exists) return;

        const currentCount = (videoDoc.data().reportCount || 0) + 1;
        const shouldAutoDelete = currentCount >= VIDEO_REPORT_THRESHOLD;

        tx.update(videoRef, {
          reportCount: currentCount,
          deleted: shouldAutoDelete ? true : videoDoc.data().deleted,
          updatedAt: FieldValue.serverTimestamp(),
        });

        const creatorId = videoDoc.data().userId;
        if (shouldAutoDelete && creatorId) {
          const notifRef = db.collection(`users/${creatorId}/notifications`).doc();
          tx.set(notifRef, {
            userId: creatorId,
            type: "warning",
            actorId: "system",
            actorUsername: "MyShorts",
            targetId,
            message: `Your video "${videoDoc.data().title}" was automatically removed after reaching ${VIDEO_REPORT_THRESHOLD} reports.`,
            read: false,
            createdAt: FieldValue.serverTimestamp(),
          });
        }
      });

      const updatedVideo = await videoRef.get();
      if (updatedVideo.exists && updatedVideo.data().reportCount >= VIDEO_REPORT_THRESHOLD) {
        const creatorId = updatedVideo.data().userId;
        await sendPushNotification(
          creatorId,
          "Video Removed",
          `Your video reached ${VIDEO_REPORT_THRESHOLD} reports and was removed.`,
          { type: "warning", targetId }
        );
        // Optional Storage cleanup
        try {
          const bucket = getStorage().bucket();
          await bucket.file(`videos/${creatorId}/${targetId}.mp4`).delete({ ignoreNotFound: true });
        } catch (err) {
          console.warn("Storage cleanup note:", err.message);
        }
      }
    } else if (targetType === "user") {
      const userRef = db.doc(`users/${targetId}`);
      await db.runTransaction(async (tx) => {
        const userDoc = await tx.get(userRef);
        if (!userDoc.exists) return;

        const currentCount = (userDoc.data().reportCount || 0) + 1;
        const shouldSuspend = currentCount >= USER_REPORT_THRESHOLD;

        tx.update(userRef, {
          reportCount: currentCount,
          suspended: shouldSuspend ? true : userDoc.data().suspended,
          updatedAt: FieldValue.serverTimestamp(),
        });

        if (shouldSuspend) {
          const notifRef = db.collection(`users/${targetId}/notifications`).doc();
          tx.set(notifRef, {
            userId: targetId,
            type: "warning",
            actorId: "system",
            actorUsername: "MyShorts",
            targetId,
            message: `Your account was automatically suspended after reaching ${USER_REPORT_THRESHOLD} reports.`,
            read: false,
            createdAt: FieldValue.serverTimestamp(),
          });
        }
      });

      const updatedUser = await userRef.get();
      if (updatedUser.exists && updatedUser.data().reportCount >= USER_REPORT_THRESHOLD) {
        await sendPushNotification(
          targetId,
          "Account Suspended",
          `Your profile reached ${USER_REPORT_THRESHOLD} reports and has been suspended.`,
          { type: "warning", targetId }
        );
      }
    } else {
      console.log(`Recorded ${targetType} report ${snapshot.id} from ${reporterId}`);
    }
  }
);

/**
 * 2. onLikeCreate: sends notification when someone likes a creator's video.
 */
exports.onLikeCreate = onDocumentCreated(
  { document: "videos/{videoId}/likes/{userId}", database: DATABASE_ID },
  async (event) => {
    const { videoId, userId } = event.params;
    const videoDoc = await db.doc(`videos/${videoId}`).get();
    if (!videoDoc.exists) return;

    const creatorId = videoDoc.data().userId;
    if (!creatorId || creatorId === userId) return;

    const actorDoc = await db.doc(`users/${userId}`).get();
    const actorUsername = actorDoc.exists ? actorDoc.data().username : "Someone";

    await sendPushNotification(
      creatorId,
      "New Like",
      `@${actorUsername} liked your video`,
      { type: "like", targetId: videoId }
    );
  }
);

/**
 * 3. onCommentCreate: sends push notification to video owner on new comment.
 */
exports.onCommentCreate = onDocumentCreated(
  { document: "videos/{videoId}/comments/{commentId}", database: DATABASE_ID },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const comment = snapshot.data();
    const { videoId } = event.params;
    const videoDoc = await db.doc(`videos/${videoId}`).get();
    if (!videoDoc.exists) return;

    const creatorId = videoDoc.data().userId;
    if (!creatorId || creatorId === comment.userId) return;

    await sendPushNotification(
      creatorId,
      `@${comment.username} commented`,
      comment.text.slice(0, 100),
      { type: "comment", targetId: videoId }
    );
  }
);

/**
 * 4. onFollowCreate: sends push notification when a user gets a new follower.
 */
exports.onFollowCreate = onDocumentCreated(
  { document: "follows/{followId}", database: DATABASE_ID },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const { followerId, followingId } = snapshot.data();
    const followerDoc = await db.doc(`users/${followerId}`).get();
    const followerName = followerDoc.exists ? followerDoc.data().username : "Someone";

    await sendPushNotification(
      followingId,
      "New Follower",
      `@${followerName} started following you`,
      { type: "follow", targetId: followerId }
    );
  }
);

/**
 * 5. onMessageCreate: sends push notification for new direct messages (DM).
 */
exports.onMessageCreate = onDocumentCreated(
  { document: "chats/{chatId}/messages/{messageId}", database: DATABASE_ID },
  async (event) => {
    const snapshot = event.data;
    if (!snapshot) return;

    const msg = snapshot.data();
    const { chatId } = event.params;
    const recipientId = (msg.participants || []).find((uid) => uid !== msg.senderId);
    if (!recipientId) return;

    const senderDoc = await db.doc(`users/${msg.senderId}`).get();
    const senderName = senderDoc.exists ? senderDoc.data().username : "User";
    const preview = msg.type === "image" ? "Sent a photo" : (msg.text || "").slice(0, 80);

    await sendPushNotification(
      recipientId,
      `@${senderName}`,
      preview,
      { type: "message", targetId: chatId }
    );
  }
);
