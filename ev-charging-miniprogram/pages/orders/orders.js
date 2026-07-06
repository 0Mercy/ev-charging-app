import api from '../../utils/api';

Page({
  data: {
    orders: [],
    loading: true,
    statusTexts: {
      0: '充电中',
      1: '待支付',
      2: '已完成',
      3: '已取消'
    },
    statusColors: {
      0: '#2563EB',
      1: '#FFC400',
      2: '#16A34A',
      3: '#64748B'
    }
  },

  onShow() {
    this.fetchOrders();
  },

  onPullDownRefresh() {
    this.fetchOrders().then(() => {
      wx.stopPullDownRefresh();
    });
  },

  fetchOrders() {
    this.setData({ loading: true });
    const app = getApp();
    return app.ensureLogin().then((ok) => {
      if (!ok) {
        this.setData({ loading: false, orders: [] });
        return;
      }
      return api.getOrders();
    })
      .then(res => {
        if (!res) return;
        if (res.code === 200 && res.data) {
          const orders = res.data.map(o => ({
            orderId: o.orderId,
            pileId: o.pileId,
            stationId: o.stationId,
            startTime: o.startTime,
            endTime: o.endTime,
            totalElectricity: o.totalElectricity || 0,
            electricityFee: o.electricityFee || 0,
            serviceFee: o.serviceFee || 0,
            totalFee: o.totalFee || 0,
            carbonEmission: o.carbonEmission || 0,
            status: o.status,
            payTime: o.payTime,
            billingDetail: (() => {
              if (o.billingDetail) {
                try {
                  return typeof o.billingDetail === 'string'
                    ? JSON.parse(o.billingDetail) : o.billingDetail;
                } catch(e) { return null; }
              }
              return null;
            })(),
            // Display
            energy: (o.totalElectricity || 0).toFixed(1),
            duration: this.calcDuration(o.startTime, o.endTime),
            stationName: o.stationId || '未知站点',
            showBreakdown: false
          }));
          this.setData({ orders, loading: false });
        } else {
          this.setData({ loading: false });
        }
      })
      .catch(() => {
        this.setData({ loading: false });
        wx.showToast({ title: '获取订单失败', icon: 'none' });
      });
  },

  calcDuration(startTime, endTime) {
    if (!startTime) return '--';
    const start = new Date(startTime).getTime();
    const end = endTime ? new Date(endTime).getTime() : Date.now();
    const diffMs = Math.max(0, end - start);
    const hours = Math.floor(diffMs / 3600000);
    const mins = Math.floor((diffMs % 3600000) / 60000);
    const secs = Math.floor((diffMs % 60000) / 1000);
    if (hours > 0) {
      return `${hours}h ${mins.toString().padStart(2, '0')}m`;
    }
    return `${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}`;
  },

  payOrder(e) {
    const orderId = e.currentTarget.dataset.id;
    wx.showLoading({ title: '支付中...' });

    api.payOrder(orderId)
      .then(res => {
        if (res.code === 200) {
          wx.showToast({ title: '支付成功', icon: 'success' });
          this.fetchOrders();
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
  },

  toggleBreakdown(e) {
    const orderId = e.currentTarget.dataset.id;
    const orders = this.data.orders.map(o => {
      if (o.orderId === orderId) {
        o.showBreakdown = !o.showBreakdown;
      }
      return o;
    });
    this.setData({ orders });
  },

  goToCharging(e) {
    const { orderid, pileid, status } = e.currentTarget.dataset;
    if (Number(status) === 0) {
      wx.navigateTo({
        url: `/pages/charging/charging?pileId=${pileid}&orderId=${orderid}`
      });
    }
  }
});
