import api from '../../utils/api';

Page({
  data: {
    stations: [],
    visibleStations: [],
    loading: true,
    keyword: '',
    activeFilter: 'all',
    filterOptions: [
      { key: 'all', label: '全部' },
      { key: 'available', label: '有空位' },
      { key: 'charging', label: '充电中' }
    ],
    mapCenter: {
      latitude: 22.5431,
      longitude: 113.9490
    },
    markers: []
  },

  onLoad() {
    this.fetchStations();
  },

  onShow() {
    if (!this.data.loading && this.data.stations.length === 0) {
      this.fetchStations();
    }
  },

  onPullDownRefresh() {
    this.fetchStations().then(() => wx.stopPullDownRefresh());
  },

  fetchStations() {
    this.setData({ loading: true });
    return api.getStations()
      .then(res => {
        if (res.code === 200 && res.data) {
          const stations = res.data.map(s => {
            const minPrice = s.minPrice !== undefined && s.minPrice !== null ? s.minPrice : null;
            const maxPrice = s.maxPrice !== undefined && s.maxPrice !== null ? s.maxPrice : null;
            return {
              stationId: s.stationId,
              name: s.name,
              address: s.address,
              latitude: s.latitude,
              longitude: s.longitude,
              totalPiles: s.totalPiles || 0,
              availablePiles: s.availablePiles || 0,
              chargingPiles: s.chargingPiles || 0,
              serviceFee: s.serviceFee,
              minPrice,
              maxPrice,
              avgRating: s.avgRating || 0,
              reviewCount: s.reviewCount || 0,
              status: s.status,
              distance: this.calcDistance(s.latitude, s.longitude),
              priceRange: minPrice && maxPrice ? `${minPrice}-${maxPrice}` : (s.serviceFee || '0.30'),
              availabilityRate: s.totalPiles ? Math.round(((s.availablePiles || 0) / s.totalPiles) * 100) : 0
            };
          });

          const center = stations.length > 0
            ? { latitude: stations[0].latitude, longitude: stations[0].longitude }
            : { latitude: 22.5431, longitude: 113.9490 };

          this.setData({ stations, mapCenter: center, loading: false }, () => {
            this.applyFilters();
          });
        } else {
          this.setData({ loading: false, visibleStations: [], markers: [] });
          wx.showToast({ title: res.message || '获取站点失败', icon: 'none' });
        }
      })
      .catch(() => {
        this.setData({ loading: false, visibleStations: [], markers: [] });
        wx.showToast({ title: '网络错误，请确认后端已启动', icon: 'none' });
      });
  },

  applyFilters() {
    const keyword = this.data.keyword.trim().toLowerCase();
    const activeFilter = this.data.activeFilter;
    let visibleStations = this.data.stations;

    if (activeFilter === 'available') {
      visibleStations = visibleStations.filter(s => s.availablePiles > 0);
    } else if (activeFilter === 'charging') {
      visibleStations = visibleStations.filter(s => s.chargingPiles > 0);
    }

    if (keyword) {
      visibleStations = visibleStations.filter(s =>
        (s.name || '').toLowerCase().includes(keyword) ||
        (s.address || '').toLowerCase().includes(keyword)
      );
    }

    const markers = this.buildMarkers(visibleStations);
    this.setData({ visibleStations, markers });
  },

  buildMarkers(stations) {
    return stations.map((s, i) => ({
      id: i,
      latitude: s.latitude || 22.54,
      longitude: s.longitude || 113.95,
      title: s.name,
      iconPath: s.availablePiles > 0 ? '/images/home-active.png' : '/images/orders-active.png',
      width: 28,
      height: 28,
      callout: {
        content: `${s.name}\n空闲 ${s.availablePiles}/${s.totalPiles}\n¥${s.priceRange}/度`,
        fontSize: 12,
        borderRadius: 8,
        padding: 8,
        display: 'BYCLICK'
      },
      label: {
        content: s.availablePiles > 0 ? `${s.availablePiles}空` : '忙',
        fontSize: 11,
        anchorX: -12,
        anchorY: -38,
        color: '#ffffff',
        bgColor: s.availablePiles > 0 ? '#14B8A6' : '#F59E0B'
      }
    }));
  },

  calcDistance(lat, lng) {
    if (!lat || !lng) return '未知';
    const baseLat = 22.5400;
    const baseLng = 113.9500;
    const dLat = (lat - baseLat) * 111000;
    const dLng = (lng - baseLng) * 111000 * Math.cos(baseLat * Math.PI / 180);
    const distKm = Math.sqrt(dLat * dLat + dLng * dLng) / 1000;
    return distKm < 0.1 ? '<100m' : distKm.toFixed(1) + 'km';
  },

  onSearchInput(e) {
    this.setData({ keyword: e.detail.value }, () => this.applyFilters());
  },

  setFilter(e) {
    this.setData({ activeFilter: e.currentTarget.dataset.key }, () => this.applyFilters());
  },

  onMarkerTap(e) {
    const markerId = e.detail.markerId;
    const station = this.data.visibleStations[markerId];
    if (station) {
      wx.navigateTo({
        url: `/pages/station/station?id=${station.stationId}`
      });
    }
  },

  goToStation(e) {
    const id = e.currentTarget.dataset.id;
    wx.navigateTo({
      url: `/pages/station/station?id=${id}`
    });
  },

  goToScan() {
    wx.navigateTo({
      url: '/pages/scan/scan'
    });
  },

  navigateToStation(e) {
    const id = e.currentTarget.dataset.id;
    const station = this.data.stations.find(s => s.stationId === id);
    if (station && station.latitude && station.longitude) {
      wx.openLocation({
        latitude: station.latitude,
        longitude: station.longitude,
        name: station.name,
        address: station.address,
        scale: 16
      });
    } else {
      wx.showToast({ title: '暂无位置信息', icon: 'none' });
    }
  }
});
