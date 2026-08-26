// All backend calls in one place.
//
// The browser only ever talks to this application's own backend. No AI provider key
// is present in the frontend, and none is ever sent to it.

const BASE = '/api';

/**
 * The backend returns a consistent error shape, so the message it provides is shown
 * to the user directly rather than replaced with a generic string.
 */
class ApiError extends Error {
  constructor(message, status, details) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.details = details || [];
  }
}

async function handleResponse(response) {
  if (response.ok) {
    return response.json();
  }

  let message = `Request failed with status ${response.status}.`;
  let details = [];

  try {
    const body = await response.json();
    if (body.message) {
      message = body.message;
    }
    if (Array.isArray(body.details) && body.details.length > 0) {
      details = body.details;
    }
  } catch {
    // Body was not JSON. Keep the generic message rather than showing raw HTML.
  }

  throw new ApiError(message, response.status, details);
}

async function postJson(path, payload) {
  const response = await fetch(`${BASE}${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  return handleResponse(response);
}

export async function uploadResume(file) {
  const formData = new FormData();
  formData.append('file', file);

  const response = await fetch(`${BASE}/resume/upload`, {
    method: 'POST',
    body: formData,
  });
  return handleResponse(response);
}

export function analyzeJob(description) {
  return postJson('/job/analyze', { description });
}

export function runMatch(resumeId, jobDescriptionId) {
  return postJson('/match', { resumeId, jobDescriptionId });
}

export function getRecommendations(resumeId, jobDescriptionId) {
  return postJson('/match/recommendations', { resumeId, jobDescriptionId });
}

export function getInterviewQuestions(jobDescriptionId) {
  return postJson('/interview/questions', { jobDescriptionId });
}

export { ApiError };
