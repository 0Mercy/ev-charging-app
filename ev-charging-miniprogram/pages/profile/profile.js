import api from '../../utils/api';

Page({
  data: {
    userInfo: null,
    showRecharge: false,
    rechargeAmount: 100,
    totalOrders: 0,
    totalEnergy: 0,
    totalCarbon: 0,
    favoriteCount: 0,
    monthlyStats: null
  },

  onShow() {
    this.fetchUserInfo();
    this.fetchStats();
    this.fetchFavorites();
    this.fetchMonthlyStats();
  },

  fetchFavorites() {
    const app = getApp();
    app.ensureLogin().then((ok) => {
      if (!ok) return null;
      return api.getFavorites();
    }).then(res => {
      if (res && res.code === 200 && res.data) {
        this.setData({ favoriteCount: res.data.length });
      }
    }).catch(() => {});
  },

  goToFavorites() {
    const app = getApp();
    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.getFavorites();
    }).then(res => {
      if (res && res.code === 200 && res.data && res.data.length > 0) {
        const names = res.data.slice(0, 3).map(item => item.stationName || item.stationId).join('、');
        wx.showModal({
          title: `已收藏 ${res.data.length} 个站点`,
          content: names,
          showCancel: false
        });
      } else if (res) {
        wx.showToast({ title: '暂无收藏站点', icon: 'none' });
      }
    });
  },

  fetchUserInfo() {
    const app = getApp();
    return app.ensureLogin().then((ok) => {
      if (ok) {
        return api.getCurrentUser()
        .then(res => {
          if (res.code === 200 && res.data) {
            this.setData({ userInfo: res.data });
            app.globalData.userInfo = res.data;
          }
        })
        .catch(err => console.error('Failed to fetch user info', err));
      }
      this.setData({ userInfo: app.globalData.userInfo || null });
      return null;
    });
  },

  fetchStats() {
    const app = getApp();
    app.ensureLogin().then((ok) => {
      if (!ok) return null;
      return api.getOrders();
    }).then(res => {
      if (res && res.code === 200 && res.data) {
        const orders = res.data;
        const completed = orders.filter(o => o.status === 2);
        let totalEnergy = 0;
        let totalCarbon = 0;
        completed.forEach(o => {
          totalEnergy += (o.totalElectricity || 0);
          totalCarbon += (o.carbonEmission || 0);
        });
        this.setData({
          totalOrders: completed.length,
          totalEnergy: totalEnergy.toFixed(1),
          totalCarbon: totalCarbon.toFixed(1)
        });
      }
    }).catch(() => {});
  },

  fetchMonthlyStats() {
    const app = getApp();
    const now = new Date();
    const month = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;

    app.ensureLogin().then((ok) => {
      if (!ok) return null;
      return api.getMonthlyStatistics(null, month);
    }).then(res => {
      if (res && res.code === 200 && res.data) {
        this.setData({ monthlyStats: res.data });
      }
    }).catch(err => {
      console.error('获取月度统计失败:', err);
    });
  },

  goToOrders() {
    wx.switchTab({ url: '/pages/orders/orders' });
  },

  showRechargeModal() {
    this.setData({ showRecharge: true });
  },

  closeRechargeModal() {
    this.setData({ showRecharge: false });
  },

  selectAmount(e) {
    const amount = parseInt(e.currentTarget.dataset.amount);
    this.setData({ rechargeAmount: amount });
  },

  confirmRecharge() {
    const app = getApp();

    wx.showLoading({ title: '充值中...' });
    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.recharge(null, this.data.rechargeAmount);
    })
      .then(res => {
        if (!res) return;
        if (res.code === 200) {
          wx.showToast({ title: '充值成功', icon: 'success' });
          this.closeRechargeModal();
          this.fetchUserInfo();
        } else {
          wx.showToast({ title: res.message || '充值失败', icon: 'none' });
        }
      })
      .catch(() => {
        wx.showToast({ title: '充值请求失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  },

  bindPhone(e) {
    const detail = e.detail || {};
    if (detail.errMsg !== 'getPhoneNumber:ok' || !detail.code) {
      wx.showToast({ title: '未获取到手机号授权', icon: 'none' });
      return;
    }

    wx.showLoading({ title: '绑定中...' });
    api.bindPhone(detail.code)
      .then(res => {
        if (res.code === 200 && res.data) {
          wx.showToast({ title: '手机号已绑定', icon: 'success' });
          this.setData({ userInfo: res.data.user });
          const app = getApp();
          app.globalData.userInfo = res.data.user;
        } else {
          wx.showToast({ title: res.message || '手机号绑定失败', icon: 'none' });
        }
      })
      .catch(() => {
        wx.showToast({ title: '手机号绑定失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  },

  logout() {
    wx.showModal({
      title: '提示',
      content: '确定要退出登录吗？',
      success: (res) => {
        if (res.confirm) {
          const app = getApp();
          app.globalData.userId = null;
          app.globalData.token = null;
          app.globalData.userInfo = null;
          this.setData({
            userInfo: null,
            totalOrders: 0,
            totalEnergy: 0,
            totalCarbon: 0
          });
          wx.showToast({ title: '已退出', icon: 'success' });
        }
      }
    });
  },

  mockAction() {
    wx.showModal({
      title: '关于项目',
      content: '电动汽车充电服务应用课程设计，包含找站、扫码充电、实时监控、计费结算与运营管理。',
      showCancel: false
    });
  }
});
