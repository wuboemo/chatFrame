// src/utils/shareId.js
export function getCurrentShareId() {
  const urlParams = new URLSearchParams(window.location.search)
  console.log("111111111111111111111"+urlParams)
  return urlParams.get('shareId') || 'oG8bAn2OSqIRLZd2fmjXUZra'
  // return urlParams.get('shareId') 
}