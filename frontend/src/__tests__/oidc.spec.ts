// OIDC 配置开关 / 授权 URL / 回调解析 / PKCE
import { describe, expect, it } from 'vitest'
import { buildAuthorizeUrl, computeCodeChallenge, getOidcConfig, parseCallback } from '../api/oidc'

describe('getOidcConfig', () => {
  it('未配置 issuer 返回 null（登录页禁用统一登录）', () => {
    expect(getOidcConfig({})).toBeNull()
    expect(getOidcConfig({ VITE_OIDC_ISSUER: '  ' })).toBeNull()
  })
  it('client 缺省 mes，端点按 Keycloak 约定推导', () => {
    const cfg = getOidcConfig({ VITE_OIDC_ISSUER: 'http://kc:8180/realms/sky-group/' })
    expect(cfg?.clientId).toBe('mes')
    expect(cfg?.authorizationEndpoint).toBe('http://kc:8180/realms/sky-group/protocol/openid-connect/auth')
    expect(cfg?.tokenEndpoint).toBe('http://kc:8180/realms/sky-group/protocol/openid-connect/token')
  })
})

describe('buildAuthorizeUrl', () => {
  it('含授权码+PKCE S256 参数', () => {
    const cfg = getOidcConfig({ VITE_OIDC_ISSUER: 'http://kc/realms/g', VITE_OIDC_REDIRECT_URI: 'http://mes/' })!
    const url = new URL(buildAuthorizeUrl(cfg, { state: 'st', nonce: 'no', codeChallenge: 'ch' }))
    expect(url.searchParams.get('response_type')).toBe('code')
    expect(url.searchParams.get('client_id')).toBe('mes')
    expect(url.searchParams.get('code_challenge')).toBe('ch')
    expect(url.searchParams.get('code_challenge_method')).toBe('S256')
    expect(url.searchParams.get('state')).toBe('st')
  })
})

describe('parseCallback / PKCE', () => {
  it('解析 code/state 与 error，普通打开返回 null', () => {
    expect(parseCallback('?code=abc&state=st')).toMatchObject({ code: 'abc', state: 'st' })
    expect(parseCallback('?error=access_denied')).toMatchObject({ error: 'access_denied' })
    expect(parseCallback('')).toBeNull()
  })
  it('challenge 为 base64url 且确定性', async () => {
    const a = await computeCodeChallenge('test-verifier')
    const b = await computeCodeChallenge('test-verifier')
    expect(a).toBe(b)
    expect(a).not.toMatch(/[+/=]/)
  })
})
