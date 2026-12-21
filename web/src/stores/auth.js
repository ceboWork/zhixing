import { defineStore } from 'pinia'
import { http, setToken, getToken } from '../api/http'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    user: null,
    ready: false
  }),
  getters: {
    logged: (s) => !!getToken() && !!s.user,
    isAdmin: (s) => s.user?.role === 'ADMIN'
  },
  actions: {
    async login(payload) {
      const data = await http.post('/api/auth/login', payload)
      setToken(data.token)
      this.user = data
      this.ready = true
      return data
    },
    async register(payload) {
      const data = await http.post('/api/auth/register', payload)
      setToken(data.token)
      this.user = data
      this.ready = true
      return data
    },
    async restore() {
      if (!getToken()) {
        this.ready = true
        return null
      }
      try {
        this.user = await http.get('/api/auth/me')
      } catch (e) {
        setToken('')
        this.user = null
      }
      this.ready = true
      return this.user
    },
    changePassword(oldPassword, newPassword) {
      return http.post('/api/auth/password', { oldPassword, newPassword })
    },
    logout() {
      setToken('')
      this.user = null
    }
  }
})
