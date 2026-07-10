import api from '../../utils/api';
import wsManager from '../../utils/websocket';
import { requestChargingSubscribeMessage } from '../../utils/notification';

Page({
  data: {
    pileId: '',
    orderId: '',
    realtimeData: {
      voltage: '0.0',
      current: '0.0',
      power: '0.0',
      energy: '0.00',
      duration: '00:00',
      temperature: '--'
    },
    currentPrice: 0.85,
    estimatedFee: '0.00',
    showBillModal: false,
    billData: null,
    startTime: null,
    totalSeconds: 0
  },

  onLoad(options) {
    if (options.pileId && options.orderId) {
      this.setData({
        pileId: options.pileId,
        orderId: options.orderId,
        startTime: Date.now()
      });

      // Fetch pile detail to get station info and pricing
      api.getPileDetail(options.pileId).then(res => {
        if (res.code === 200 && res.data && res.data.stationId) {
          // Get pricing rules to find current price
          api.getPricingRules(res.data.stationId).then(pRes => {
            if (pRes.code === 200 && pRes.data) {
              const hour = new Date().getHours();
              let currentPrice = 0.85; // default flat price
              for (const rule of pRes.data) {
                const s = rule.startHour;
                const e = rule.endHour;
                let inRange = false;
                if (s < e) {
                  inRange = hour >= s && hour < e;
                } else {
                  inRange = hour >= s || hour < e;
                }
                if (inRange) {
                  currentPrice = rule.pricePerKwh;
                  break;
                }
              }
              this.setData({ currentPrice });
            }
          });
        }
      });

      this.startMonitoring();
      this.requestSubscribeIfNeeded();
    } else {
      wx.showToast({ title: '参数错误', icon: 'none' });
      setTimeout(() => wx.navigateBack(), 1500);
    }
  },

  onUnload() {
    wsManager.disconnect();
    if (this._durationTimer) clearInterval(this._durationTimer);
  },

  requestSubscribeIfNeeded() {
    if (this._subscribeRequested) return;
    this._subscribeRequested = true;
    requestChargingSubscribeMessage();
  },

  startMonitoring() {
    // Update duration timer
    this._durationTimer = setInterval(() => {
      if (this.data.startTime) {
        const elapsed = Math.floor((Date.now() - this.data.startTime) / 1000);
        const mins = Math.floor(elapsed / 60).toString().padStart(2, '0');
        const secs = (elapsed % 60).toString().padStart(2, '0');
        this.setData({
          'realtimeData.duration': `${mins}:${secs}`,
          totalSeconds: elapsed
        });
      }
    }, 1000);

    // Connect WebSocket by orderId
    wsManager.onMessage((data) => {
      const update = {
        voltage: (data.voltage || 0).toFixed(1),
        current: (data.current || 0).toFixed(1),
        power: (data.power || 0).toFixed(2),
        energy: (data.energy || 0).toFixed(2),
        estimatedMinutes: data.estimatedMinutes !== undefined ? data.estimatedMinutes : null
      };
      this.setData({ realtimeData: { ...this.data.realtimeData, ...update } });
      this.calculateEstimatedFee(data.energy);
    });

    wsManager.connectByOrderId(this.data.orderId);
  },

  calculateEstimatedFee(energy) {
    const e = parseFloat(energy) || 0;
    const fee = (e * this.data.currentPrice).toFixed(2);
    this.setData({ estimatedFee: fee });
  },

  stopCharging() {
    wx.showModal({
      title: '确认结束',
      content: '确定要结束本次充电吗？',
      success: (res) => {
        if (res.confirm) {
          this.executeStop();
        }
      }
    });
  },

  executeStop() {
    wx.showLoading({ title: '结算中...' });
    wsManager.disconnect();
    if (this._durationTimer) {
      clearInterval(this._durationTimer);
    }

    api.stopCharging(this.data.orderId)
      .then(res => {
        if (res.code === 200 && res.data) {
          const d = res.data;
          this.setData({
            showBillModal: true,
            billData: {
              orderId: d.orderId,
              energy: d.totalElectricity || 0,
              duration: this.data.realtimeData.duration,
              energyFee: d.electricityFee || 0,
              serviceFee: d.serviceFee || 0,
              totalFee: d.totalFee || 0,
              carbonEmission: d.carbonEmission || 0,
              billingDetail: (() => {
                if (d.billingDetail) {
                  try {
                    return typeof d.billingDetail === 'string'
                      ? JSON.parse(d.billingDetail) : d.billingDetail;
                  } catch(e) { return null; }
                }
                return null;
              })()
            }
          });
        } else {
          wx.showToast({ title: res.message || '结算失败', icon: 'none' });
        }
      })
      .catch(() => {
        wx.showToast({ title: '结算请求失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  },

  payOrder() {
    wx.showLoading({ title: '支付中...' });

    api.payOrder(this.data.orderId)
      .then(res => {
        if (res.code === 200) {
          wx.showToast({ title: '支付成功', icon: 'success' });
          setTimeout(() => {
            wx.switchTab({ url: '/pages/orders/orders' });
          }, 1500);
        } else {
          wx.showToast({ title: res.message || '支付失败', icon: 'none' });
        }
      })
      .catch(() => {
        wx.showToast({ title: '支付请求失败', icon: 'none' });
      })
      .finally(() => {
        wx.hideLoading();
      });
  }
});
