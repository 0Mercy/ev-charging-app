import api from '../../utils/api';
import { requestChargingSubscribeMessage } from '../../utils/notification';

Page({
  data: {
    inputValue: '',
    pileDetail: null,
    statusTexts: { 0: '空闲', 1: '充电中', 2: '故障', 3: '离线' },
    statusColors: { 0: '#16A34A', 1: '#2563EB', 2: '#DC2626', 3: '#64748B' }
  },

  onLoad(options) {
    if (options.pileId) {
      this.setData({ inputValue: options.pileId });
      this.queryPile();
    }
  },

  onInputChange(e) {
    this.setData({ inputValue: e.detail.value });
  },

  queryPile() {
    const pileId = this.data.inputValue.trim();
    if (!pileId) {
      wx.showToast({ title: '请输入电桩编号', icon: 'none' });
      return;
    }

    wx.showLoading({ title: '查询中...' });
    api.getPileDetail(pileId)
      .then(res => {
        if (res.code === 200 && res.data) {
          const p = res.data;
          this.setData({
            pileDetail: {
              pileId: p.pileId,
              name: p.pileName || p.pileId,
              stationId: p.stationId,
              stationName: p.stationId || '未绑定站点',
              status: p.status,
              power: (p.powerRating || 60) + 'kW',
              currentPower: p.currentPower || 0,
              currentPeriod: this.getCurrentPeriod(),
              currentPrice: this.getDefaultCurrentPrice()
            }
          });
        } else {
          wx.showToast({ title: res.message || '未找到该电桩', icon: 'none' });
          this.setData({ pileDetail: null });
        }
      })
      .catch(() => {
        wx.showToast({ title: '查询失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  },

  getCurrentPeriod() {
    const hour = new Date().getHours();
    if ((hour >= 8 && hour < 12) || (hour >= 17 && hour < 21)) return '峰时';
    if (hour >= 12 && hour < 17) return '平时';
    return '谷时';
  },

  getDefaultCurrentPrice() {
    const period = this.getCurrentPeriod();
    if (period === '峰时') return '1.20';
    if (period === '平时') return '0.85';
    return '0.45';
  },

  goReserve() {
    const p = this.data.pileDetail;
    wx.navigateTo({
      url: `/pages/reserve/reserve?pileId=${p.pileId}&stationId=${p.stationId || ''}&pileName=${p.name || p.pileId}`
    });
  },

  startCharging() {
    const pileId = this.data.pileDetail.pileId;

    wx.showLoading({ title: '启动中...' });
    const app = getApp();
    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.startCharging(pileId);
    })
      .then(res => {
        if (!res) return;
        if (res.code === 200 && res.data) {
          requestChargingSubscribeMessage().finally(() => {
            wx.showToast({ title: '启动成功', icon: 'success' });
            setTimeout(() => {
              wx.redirectTo({
                url: `/pages/charging/charging?pileId=${pileId}&orderId=${res.data.orderId}`
              });
            }, 800);
          });
        } else {
          wx.showToast({ title: res.message || '启动失败', icon: 'none' });
        }
      })
      .catch(() => {
        wx.showToast({ title: '启动失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  }
});
