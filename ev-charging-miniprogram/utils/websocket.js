const { WEBSOCKET_BASE_URL } = require('./config');

class WebSocketManager {
  constructor() {
    this.socketTask = null;
    this.isConnected = false;
    this.reconnectTimer = null;
    this.connectKey = null;   // 'pileId' or 'orderId'
    this.connectValue = null;
    this.onMessageCallback = null;
    this.mockTimer = null;
    this.baseUrl = WEBSOCKET_BASE_URL;
  }

  connectByPileId(pileId) {
    this.connectKey = 'pileId';
    this.connectValue = pileId;
    this.connect(`${this.baseUrl}?pileId=${pileId}`);
  }

  connectByOrderId(orderId) {
    this.connectKey = 'orderId';
    this.connectValue = orderId;
    this.connect(`${this.baseUrl}?orderId=${orderId}`);
  }

  connect(url) {
    if (this.isConnected) return;

    console.log('[WS] Connecting:', url);

    this.socketTask = wx.connectSocket({
      url: url,
      success: () => console.log('[WS] Connection request sent'),
      fail: (err) => {
        console.error('[WS] Connection failed:', err);
        this.startMockDataFallback();
        this.scheduleReconnect();
      }
    });

    this.socketTask.onOpen(() => {
      console.log('[WS] Connected');
      this.isConnected = true;
      this.stopMockData();
      if (this.reconnectTimer) {
        clearTimeout(this.reconnectTimer);
        this.reconnectTimer = null;
      }
    });

    this.socketTask.onMessage((res) => {
      try {
        const data = JSON.parse(res.data);
        // Ignore pong messages
        if (data.type === 'pong') return;
        if (this.onMessageCallback) {
          this.onMessageCallback(data);
        }
      } catch (e) {
        console.error('[WS] Parse error:', e);
      }
    });

    this.socketTask.onClose(() => {
      console.log('[WS] Closed');
      this.isConnected = false;
      this.scheduleReconnect();
    });

    this.socketTask.onError((err) => {
      console.error('[WS] Error:', err);
      this.isConnected = false;
    });

    // Start mock data as fallback (will be stopped on successful connection)
    this.startMockDataFallback();
  }

  // Mock data fallback for demo when WebSocket/backend is unavailable
  startMockDataFallback() {
    if (this.mockTimer) return;

    let energy = 0;
    let power = 45 + Math.random() * 3;
    let voltage = 380;
    let current = 120;

    this.mockTimer = setInterval(() => {
      if (!this.onMessageCallback) return;

      // Simulate realistic fluctuations
      voltage = 380 + (Math.random() - 0.5) * 10;
      current = 120 + (Math.random() - 0.5) * 5;
      power = (voltage * current) / 1000;
      energy += power * (1 / 3600); // 1 second worth of kWh

      this.onMessageCallback({
        voltage: voltage.toFixed(1),
        current: current.toFixed(1),
        power: power.toFixed(2),
        energy: energy.toFixed(4),
        temperature: (25 + Math.random() * 10).toFixed(1),
        timestamp: Date.now()
      });
    }, 1000);
  }

  stopMockData() {
    if (this.mockTimer) {
      clearInterval(this.mockTimer);
      this.mockTimer = null;
    }
  }

  onMessage(callback) {
    this.onMessageCallback = callback;
  }

  scheduleReconnect() {
    if (this.reconnectTimer) return;
    this.reconnectTimer = setTimeout(() => {
      console.log('[WS] Attempting reconnect...');
      if (this.connectKey === 'orderId') {
        this.connectByOrderId(this.connectValue);
      } else if (this.connectKey === 'pileId') {
        this.connectByPileId(this.connectValue);
      }
    }, 3000);
  }

  disconnect() {
    this.stopMockData();

    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }

    if (this.socketTask) {
      try {
        this.socketTask.close();
      } catch (e) {
        // ignore
      }
      this.socketTask = null;
    }
    this.isConnected = false;
    this.onMessageCallback = null;
  }
}

export default new WebSocketManager();
