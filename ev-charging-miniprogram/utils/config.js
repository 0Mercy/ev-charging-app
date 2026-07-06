const HTTP_BASE_URL = 'http://127.0.0.1:8080';

const toWebSocketUrl = (httpUrl) => {
  if (httpUrl.startsWith('https://')) {
    return `wss://${httpUrl.slice('https://'.length)}/ws/charging`;
  }
  if (httpUrl.startsWith('http://')) {
    return `ws://${httpUrl.slice('http://'.length)}/ws/charging`;
  }
  return `${httpUrl}/ws/charging`;
};

module.exports = {
  HTTP_BASE_URL,
  WEBSOCKET_BASE_URL: toWebSocketUrl(HTTP_BASE_URL)
};
