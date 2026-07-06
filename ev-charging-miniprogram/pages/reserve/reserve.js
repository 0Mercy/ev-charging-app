import api from '../../utils/api';

Page({
  data: {
    pileId: '',
    stationId: '',
    pileName: '',
    reservations: [],
    activeTab: 'list', // 'list' | 'create'
    // Create form
    reserveDate: '',
    startHour: 8,
    startMinute: 0,
    startMinuteIndex: 0,
    endHour: 9,
    endMinute: 0,
    endMinuteIndex: 0,
    remark: '',
    hours: Array.from({length: 24}, (_, i) => i),
    minutes: ['00', '15', '30', '45'],
    statusTexts: { 0: '已预约', 1: '已使用', 2: '已取消', 3: '已过期' },
    statusColors: { 0: '#2563EB', 1: '#16A34A', 2: '#64748B', 3: '#F59E0B' }
  },

  onLoad(options) {
    // Initialize date to tomorrow
    const tomorrow = new Date();
    tomorrow.setDate(tomorrow.getDate() + 1);
    const dateStr = `${tomorrow.getFullYear()}-${String(tomorrow.getMonth() + 1).padStart(2, '0')}-${String(tomorrow.getDate()).padStart(2, '0')}`;
    this.setData({ reserveDate: dateStr });

    if (options.pileId) {
      this.setData({
        pileId: options.pileId,
        stationId: options.stationId || '',
        pileName: options.pileName || options.pileId
      });
    }
    this.fetchReservations();
  },

  switchTab(e) {
    const tab = e.currentTarget.dataset.tab;
    this.setData({ activeTab: tab });
    if (tab === 'list') {
      this.fetchReservations();
    }
  },

  fetchReservations() {
    const app = getApp();
    return app.ensureLogin().then((ok) => {
      if (!ok) return;
      return api.getReservations();
    }).then(res => {
      if (res && res.code === 200 && res.data) {
        this.setData({ reservations: res.data });
      }
    }).catch(() => {});
  },

  onDateChange(e) {
    this.setData({ reserveDate: e.detail.value });
  },

  onStartHourChange(e) {
    this.setData({ startHour: parseInt(e.detail.value) });
  },

  onStartMinChange(e) {
    const index = parseInt(e.detail.value);
    this.setData({
      startMinuteIndex: index,
      startMinute: parseInt(this.data.minutes[index])
    });
  },

  onEndHourChange(e) {
    this.setData({ endHour: parseInt(e.detail.value) });
  },

  onEndMinChange(e) {
    const index = parseInt(e.detail.value);
    this.setData({
      endMinuteIndex: index,
      endMinute: parseInt(this.data.minutes[index])
    });
  },

  onRemarkInput(e) {
    this.setData({ remark: e.detail.value });
  },

  submitReservation() {
    const app = getApp();

    if (!this.data.pileId) {
      wx.showToast({ title: '请先选择充电桩', icon: 'none' });
      return;
    }

    const { reserveDate, startHour, startMinute, endHour, endMinute, remark } = this.data;
    const startTime = `${reserveDate} ${String(startHour).padStart(2, '0')}:${String(startMinute).padStart(2, '0')}:00`;
    const endTime = `${reserveDate} ${String(endHour).padStart(2, '0')}:${String(endMinute).padStart(2, '0')}:00`;

    if (new Date(startTime) >= new Date(endTime)) {
      wx.showToast({ title: '结束时间必须晚于开始时间', icon: 'none' });
      return;
    }

    wx.showLoading({ title: '预约中...' });
    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.createReservation(null, this.data.pileId, this.data.stationId, startTime, endTime, remark);
    })
      .then(res => {
        if (!res) return;
        if (res.code === 200) {
          wx.showToast({ title: '预约成功', icon: 'success' });
          this.setData({ activeTab: 'list' });
          this.fetchReservations();
        } else {
          wx.showToast({ title: res.message || '预约失败', icon: 'none' });
        }
      })
      .catch(() => wx.showToast({ title: '预约失败', icon: 'none' }))
      .finally(() => wx.hideLoading());
  },

  cancelReservation(e) {
    const id = e.currentTarget.dataset.id;
    const app = getApp();

    wx.showModal({
      title: '确认取消',
      content: '确定要取消此预约吗？',
      success: (res) => {
        if (res.confirm) {
          app.ensureLogin().then((ok) => {
            if (!ok) return null;
            return api.cancelReservation(id);
          }).then(res => {
            if (!res) return;
            if (res.code === 200) {
              wx.showToast({ title: '已取消', icon: 'success' });
              this.fetchReservations();
            } else {
              wx.showToast({ title: res.message || '取消失败', icon: 'none' });
            }
          }).catch(() => {
            wx.showToast({ title: '取消失败', icon: 'none' });
          });
        }
      }
    });
  }
});
