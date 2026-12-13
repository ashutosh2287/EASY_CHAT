"use strict";

/**
 * Helper functions for disappearing messages feature.
 * Pure computation helpers; no Firebase Admin SDK dependencies.
 */

/** Allowed disappearing message durations in seconds. */
const ALLOWED_DURATIONS = [0, 86400, 604800, 7776000]; // 0, 24h, 7d, 90d

/**
 * Checks if a duration value is allowed.
 * @param {number} value - Duration in seconds.
 * @returns {boolean} True if value is allowed.
 */
function isAllowedDuration(value) {
  return ALLOWED_DURATIONS.includes(value);
}

/**
 * Converts a duration in seconds to a human-readable string.
 * @param {number} seconds - Duration in seconds.
 * @returns {string} Human-readable duration string.
 */
function durationToDisplayString(seconds) {
  switch (seconds) {
    case 0:
      return "Off";
    case 86400:
      return "24 hours";
    case 604800:
      return "7 days";
    case 7776000:
      return "90 days";
    default:
      return "Custom";
  }
}

/**
 * Parses a display string back to seconds.
 * @param {string} displayString - Human-readable duration string.
 * @returns {number} Duration in seconds.
 */
function displayStringToDuration(displayString) {
  switch (displayString) {
    case "Off":
      return 0;
    case "24 hours":
      return 86400;
    case "7 days":
      return 604800;
    case "90 days":
      return 7776000;
    default:
      return 0;
  }
}

/**
 * Checks if a message is expired based on its expireAt timestamp.
 * @param {Object} message - Message data with expireAt field.
 * @param {number} now - Current timestamp in milliseconds.
 * @returns {boolean} True if message is expired.
 */
function isExpired(message, now = Date.now()) {
  if (!message || !message.expireAt) {
    return false;
  }
  const expireAt = message.expireAt instanceof Date
    ? message.expireAt.getTime()
    : (message.expireAt.toMillis ? message.expireAt.toMillis() : message.expireAt);
  return expireAt <= now;
}

/**
 * Calculates the expireAt timestamp for a message given the room's disappearAfterSec.
 * @param {number} disappearAfterSec - Duration in seconds.
 * @param {number} baseTime - Base timestamp in milliseconds (defaults to now).
 * @returns {number} Expire timestamp in milliseconds.
 */
function calculateExpireAt(disappearAfterSec, baseTime = Date.now()) {
  if (!disappearAfterSec || disappearAfterSec <= 0) {
    return 0;
  }
  return baseTime + disappearAfterSec * 1000;
}

/**
 * Deletes Storage files for a message.
 * @param {string[]} filePaths - Array of Storage file paths.
 * @returns {Promise<void>}
 */
async function deleteStorageFiles(filePaths) {
  const { getStorage } = require("firebase-admin/storage");
  const bucket = getStorage().bucket();
  
  for (const path of filePaths) {
    try {
      await bucket.file(path).delete({ ignoreNotFound: true });
    } catch (error) {
      // Log but don't throw; best effort cleanup
      console.warn("Could not delete Storage file", { path, error: String(error) });
    }
  }
}

/**
 * Chunks an array into smaller arrays of a given size.
 * @param {Array} array - The array to chunk.
 * @param {number} size - Size of each chunk.
 * @returns {Array<Array>} Array of chunks.
 */
function chunk(array, size = 500) {
  const chunks = [];
  for (let i = 0; i < array.length; i += size) {
    chunks.push(array.slice(i, i + size));
  }
  return chunks;
}

module.exports = {
  ALLOWED_DURATIONS,
  isAllowedDuration,
  durationToDisplayString,
  displayStringToDuration,
  isExpired,
  calculateExpireAt,
  deleteStorageFiles,
  chunk,
};