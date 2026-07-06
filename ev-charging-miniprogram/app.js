import api from './utils/api';
const { HTTP_BASE_URL } = require('./utils/config');

App({
  globalData: {
    userInfo: null,
    userId: null,
    token: null,
    baseUrl: HTTP_BASE_URL,
    mockLoginEnabled: true
  },

  onLaunch() {
    this.loginPromise = this.login();
  },

  ensureLogin() {
    if (this.globalData.token) {
      return Promise.resolve(true);
    }
    if (!this.loginPromise) {
      this.loginPromise = this.login();
    }
    return this.loginPromise;
  },

  login() {
    return new Promise((resolve) => {
      wx.login({
        success: (loginRes) => {
          if (!loginRes.code) {
            console.error('wx.login did not return code', loginRes);
            this.setupFallbackUser();
            resolve(false);
            return;
          }

          api.login({
            code: loginRes.code,
            nickname: 'EV User',
            avatarUrl: 'https://mmbiz.qpic.cn/mmbiz/icTdbqWNOwNRna42FI242Lcia07jQodd2FJGIYQfG0LAJGFxM4FbnQP6yfMxBgJ0F3YRqJCJ1aPAK2dQagdusBZg/0'
          }).then(res => {
            if (res.code === 200 && res.data) {
              this.applyLoginResult(res.data);
              this.loginPromise = null;
              resolve(true);
            } else {
              console.error('Login failed', res.message);
              this.setupFallbackUser();
              this.loginPromise = null;
              resolve(false);
            }
          }).catch(err => {
            console.error('Login request failed', err);
            this.setupFallbackUser();
            this.loginPromise = null;
            resolve(false);
          });
        },
        fail: (err) => {
          console.error('wx.login failed', err);
          this.setupFallbackUser();
          this.loginPromise = null;
          resolve(false);
        }
      });
    });
  },

  applyLoginResult(loginData) {
    this.globalData.token = loginData.token;
    this.globalData.userInfo = loginData.user;
    this.globalData.userId = loginData.user.id;
    console.log('Login successful', loginData.user);
  },

  setupFallbackUser() {
    if (!this.globalData.mockLoginEnabled) return;
    this.globalData.userId = 1;
    this.globalData.token = '';
    this.globalData.userInfo = {
      id: 1,
      nickname: 'EV User',
      balance: 150.00
    };
  }
});
