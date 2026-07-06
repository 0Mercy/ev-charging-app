import api from '../../utils/api';

Page({
  data: {
    stationId: null,
    station: {},
    piles: [],
    pricingRules: [],
    // 评价
    reviews: [],
    avgRating: 0,
    reviewCount: 0,
    showReviewForm: false,
    reviewRating: 5,
    reviewContent: '',
    // 收藏
    isFavorited: false,
    // UI
    starList: [1, 2, 3, 4, 5],
    pileStats: { available: 0, charging: 0, fault: 0, offline: 0 },
    statusTexts: { 0: '空闲', 1: '充电中', 2: '故障', 3: '离线' },
    statusColors: { 0: '#16A34A', 1: '#2563EB', 2: '#DC2626', 3: '#64748B' },
    statusClasses: { 0: 'idle', 1: 'charging', 2: 'fault', 3: 'offline' }
  },

  onLoad(options) {
    if (options.id) {
      this.setData({ stationId: options.id });
      this.fetchAll();
    }
  },

  onPullDownRefresh() {
    this.fetchAll().then(() => wx.stopPullDownRefresh());
  },

  fetchAll() {
    const { stationId } = this.data;
    const app = getApp();

    wx.showLoading({ title: '加载中...' });

    return app.ensureLogin().then(() => Promise.all([
        api.getStation(stationId),
        api.getStationPiles(stationId),
        api.getPricingRules(stationId),
        api.getStationReviews(stationId),
        api.getStationRating(stationId),
        api.checkFavorite(stationId)
      ]))
      .then(([stationRes, pilesRes, pricingRes, reviewsRes, ratingRes, favRes]) => {
      const data = {};

      if (stationRes.code === 200 && stationRes.data) {
        data.station = stationRes.data;
      }

      if (pilesRes.code === 200 && pilesRes.data) {
        const pileStats = { available: 0, charging: 0, fault: 0, offline: 0 };
        data.piles = pilesRes.data.map(p => {
          if (p.status === 0) pileStats.available += 1;
          if (p.status === 1) pileStats.charging += 1;
          if (p.status === 2) pileStats.fault += 1;
          if (p.status === 3) pileStats.offline += 1;
          return {
          pileId: p.pileId,
          stationId: p.stationId,
          name: p.pileName || p.pileId,
          status: p.status,
          statusText: this.data.statusTexts[p.status] || '未知',
          statusClass: this.data.statusClasses[p.status] || 'offline',
          power: (p.powerRating || 60) + 'kW',
          currentPower: p.currentPower || 0
          };
        });
        data.pileStats = pileStats;
      }

      if (pricingRes.code === 200 && pricingRes.data) {
        data.pricingRules = pricingRes.data;
      }

      if (reviewsRes.code === 200 && reviewsRes.data) {
        data.reviews = reviewsRes.data;
      }

      if (ratingRes.code === 200 && ratingRes.data) {
        data.avgRating = ratingRes.data.avgRating || 0;
        data.reviewCount = ratingRes.data.reviewCount || 0;
      }

      if (favRes.code === 200 && favRes.data) {
        data.isFavorited = favRes.data.favorited;
      }

      this.setData(data);
    }).catch(err => {
      console.error('Failed to fetch station data', err);
      wx.showToast({ title: '获取数据失败', icon: 'none' });
    }).finally(() => wx.hideLoading());
  },

  // ========== 导航 ==========
  navigateToStation() {
    const s = this.data.station;
    if (s.latitude && s.longitude) {
      wx.openLocation({
        latitude: s.latitude,
        longitude: s.longitude,
        name: s.name,
        address: s.address,
        scale: 16
      });
    } else {
      wx.showToast({ title: '暂无位置信息', icon: 'none' });
    }
  },

  // ========== 收藏 ==========
  toggleFavorite() {
    const app = getApp();
    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.toggleFavorite(this.data.stationId);
    }).then(res => {
      if (!res) return;
      if (res.code === 200 && res.data) {
        this.setData({ isFavorited: res.data.favorited });
        wx.showToast({ title: res.data.message, icon: 'success' });
      }
    });
  },

  // ========== 评价 ==========
  showReview() { this.setData({ showReviewForm: true }); },
  hideReview() { this.setData({ showReviewForm: false }); },

  setRating(e) {
    this.setData({ reviewRating: parseInt(e.currentTarget.dataset.rating) });
  },

  onReviewInput(e) {
    this.setData({ reviewContent: e.detail.value });
  },

  submitReview() {
    const app = getApp();
    const { stationId, reviewRating, reviewContent } = this.data;

    app.ensureLogin().then((ok) => {
      if (!ok) {
        wx.showToast({ title: '请先登录', icon: 'none' });
        return null;
      }
      return api.submitReview(stationId, null, reviewRating, reviewContent);
    }).then(res => {
      if (!res) return;
      if (res.code === 200) {
        wx.showToast({ title: '评价成功', icon: 'success' });
        this.setData({ showReviewForm: false, reviewContent: '' });
        // Refresh reviews
        Promise.all([
          api.getStationReviews(stationId),
          api.getStationRating(stationId)
        ]).then(([revRes, ratRes]) => {
          const data = {};
          if (revRes.code === 200) data.reviews = revRes.data;
          if (ratRes.code === 200) {
            data.avgRating = ratRes.data.avgRating || 0;
            data.reviewCount = ratRes.data.reviewCount || 0;
          }
          this.setData(data);
        });
      } else {
        wx.showToast({ title: res.message || '评价失败', icon: 'none' });
      }
    });
  },

  handlePileTap(e) {
    const { id, status } = e.currentTarget.dataset;
    const statusNumber = Number(status);

    if (statusNumber === 0) {
      wx.navigateTo({ url: `/pages/scan/scan?pileId=${id}` });
    } else {
      wx.showToast({
        title: `该电桩当前${this.data.statusTexts[statusNumber] || '不可用'}`,
        icon: 'none'
      });
    }
  }
});
