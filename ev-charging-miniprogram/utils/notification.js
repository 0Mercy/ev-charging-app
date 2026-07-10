const { SUBSCRIBE_TEMPLATES } = require('./config');

function getConfiguredTemplateIds() {
  const templates = SUBSCRIBE_TEMPLATES || {};
  return Object.values(templates).filter((id) => typeof id === 'string' && id.trim());
}

/**
 * 充电启动后请求一次性订阅消息授权，用于充电完成/异常提醒。
 * 模板 ID 需在微信公众平台「订阅消息」中创建后填入 config.js。
 */
function requestChargingSubscribeMessage() {
  const tmplIds = getConfiguredTemplateIds();
  if (!tmplIds.length) {
    return Promise.resolve({ skipped: true, reason: 'NO_TEMPLATE_ID' });
  }

  return new Promise((resolve) => {
    wx.requestSubscribeMessage({
      tmplIds,
      success(res) {
        resolve({ skipped: false, result: res });
      },
      fail(err) {
        console.warn('[subscribe] request failed', err);
        resolve({ skipped: false, error: err });
      }
    });
  });
}

module.exports = {
  requestChargingSubscribeMessage
};
