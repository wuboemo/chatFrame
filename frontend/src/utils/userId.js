// src/utils/userId.js
export function getCurrentUserId() {
  const urlParams = new URLSearchParams(window.location.search)
  return urlParams.get('userId') || 'anonymous'
}