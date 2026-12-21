const TOKEN_KEY = 'zhixing_token'

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export function setToken(token) {
  if (token) localStorage.setItem(TOKEN_KEY, token)
  else localStorage.removeItem(TOKEN_KEY)
}

export class ApiError extends Error {
  constructor(code, message) {
    super(message)
    this.code = code
  }
}

async function request(method, path, body) {
  const headers = {}
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`

  let res
  try {
    res = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    })
  } catch (e) {
    throw new ApiError(-1, '网络不可用，请检查服务是否已启动')
  }

  let payload
  try {
    payload = await res.json()
  } catch (e) {
    throw new ApiError(res.status, `服务返回异常（${res.status}）`)
  }

  if (payload.code !== 0) {
    if (payload.code === 401) setToken('')
    throw new ApiError(payload.code, payload.msg || '请求失败')
  }
  return payload.data
}

export const http = {
  get: (path) => request('GET', path),
  post: (path, body = {}) => request('POST', path, body),
  put: (path, body = {}) => request('PUT', path, body),
  del: (path) => request('DELETE', path)
}

export function qs(params) {
  const usp = new URLSearchParams()
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== '') usp.append(k, v)
  })
  const text = usp.toString()
  return text ? `?${text}` : ''
}
