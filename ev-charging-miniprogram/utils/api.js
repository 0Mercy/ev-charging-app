const { HTTP_BASE_URL } = require('./config');

const request = (url, method, data) => {
  return new Promise((resolve) => {
    const app = getApp();
    const baseUrl = app && app.globalData.baseUrl ? app.globalData.baseUrl : HTTP_BASE_URL;
    const token = app ? app.globalData.token : '';

    wx.request({
      url: `${baseUrl}${url}`,
      method: method,
      data: data,
      header: {
        'Content-Type': 'application/json',
        'Authorization': token ? `Bearer ${token}` : ''
      },
      success: (res) => {
        if (res.statusCode === 200 || res.statusCode === 401) {
          resolve(res.data);
        } else {
          resolve({ code: res.statusCode, message: '请求失败', data: null });
        }
      },
      fail: (err) => {
        console.error(`[API] ${method} ${url} failed:`, err);
        resolve({ code: 500, message: '网络请求失败，请确认后端已启动', data: null });
      }
    });
  });
};

const api = {
  login: ({ code, nickname, avatarUrl }) =>
    request('/api/user/login', 'POST', { code, nickname, avatarUrl }),

  getCurrentUser: () =>
    request('/api/user/me', 'GET'),

  getUserInfo: (userId) =>
    request(userId ? `/api/user/${userId}` : '/api/user/me', 'GET'),

  recharge: (userId, amount) =>
    request('/api/user/recharge', 'POST', { amount }),

  bindPhone: (code) =>
    request('/api/user/bind-phone', 'POST', { code }),

  getStations: () =>
    request('/api/station/list', 'GET'),

  getStation: (stationId) =>
    request(`/api/station/${stationId}`, 'GET'),

  getStationPiles: (stationId) =>
    request(`/api/station/${stationId}/piles`, 'GET'),

  getStationReviews: (stationId) =>
    request(`/api/station/${stationId}/reviews`, 'GET'),

  getStationRating: (stationId) =>
    request(`/api/station/${stationId}/rating`, 'GET'),

  submitReview: (stationId, userId, rating, content, orderId) =>
    request(`/api/station/${stationId}/review`, 'POST', { rating, content, orderId }),

  toggleFavorite: (stationId) =>
    request(`/api/station/${stationId}/favorite`, 'POST', {}),

  getFavorites: () =>
    request('/api/station/favorites', 'GET'),

  checkFavorite: (stationId) =>
    request(`/api/station/${stationId}/favorite/check`, 'GET'),

  getPileDetail: (pileId) =>
    request(`/api/charge/pile/${pileId}`, 'GET'),

  getAllPiles: (status) => {
    const query = status !== undefined && status !== null ? `?status=${status}` : '';
    return request(`/api/charge/piles${query}`, 'GET');
  },

  startCharging: (pileId) =>
    request('/api/charge/start', 'POST', { pileId }),

  stopCharging: (orderId) =>
    request('/api/charge/stop', 'POST', { orderId }),

  getOrders: () =>
    request('/api/order/list', 'GET'),

  getOrder: (orderId) =>
    request(`/api/order/${orderId}`, 'GET'),

  payOrder: (orderId) =>
    request('/api/order/pay', 'POST', { orderId }),

  getMonthlyStatistics: (userId, month) => {
    const query = month ? `?month=${month}` : '';
    return request(`/api/order/statistics${query}`, 'GET');
  },

  createReservation: (userId, pileId, stationId, reserveStart, reserveEnd, remark) =>
    request('/api/reserve', 'POST', { pileId, stationId, reserveStart, reserveEnd, remark }),

  getReservations: () =>
    request('/api/reserve/list', 'GET'),

  cancelReservation: (id) =>
    request(`/api/reserve/${id}/cancel`, 'POST', {}),

  getDashboard: () =>
    request('/api/admin/dashboard', 'GET'),

  getPricingRules: (stationId) =>
    request(`/api/admin/pricing/${stationId}`, 'GET'),

  getAlerts: () =>
    request('/api/admin/alerts', 'GET'),

  resolveAlert: (alertId) =>
    request(`/api/admin/alerts/${alertId}/resolve`, 'POST')
};

export default api;
