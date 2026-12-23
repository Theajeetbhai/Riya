/**
 * Lightweight session conversation store with rolling window trimming
 * and user preference tracking.
 */
export class SessionStore {
  constructor(maxMessages = 24) {
    this.maxMessages = maxMessages;
    this.sessions = new Map();
  }

  getOrCreate(sessionId = "default") {
    if (!this.sessions.has(sessionId)) {
      this.sessions.set(sessionId, {
        id: sessionId,
        messages: [],
        preferences: {},
        updatedAt: Date.now(),
      });
    }
    return this.sessions.get(sessionId);
  }

  appendMessage(sessionId, role, content) {
    const session = this.getOrCreate(sessionId);
    session.messages.push({ role, content, timestamp: Date.now() });
    if (session.messages.length > this.maxMessages) {
      session.messages = session.messages.slice(-this.maxMessages);
    }
    session.updatedAt = Date.now();
    return session;
  }

  updatePreferences(sessionId, prefs = {}) {
    const session = this.getOrCreate(sessionId);
    session.preferences = { ...session.preferences, ...prefs };
    session.updatedAt = Date.now();
    return session.preferences;
  }

  clear(sessionId) {
    this.sessions.delete(sessionId);
  }
}
