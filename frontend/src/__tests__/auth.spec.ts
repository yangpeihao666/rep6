// 角色菜单显隐与登录落地页
import { describe, expect, it } from 'vitest'
import { canAccessMenu, homePathFor } from '../stores/auth'

describe('homePathFor', () => {
  it('纯操作员直达车间工单', () => {
    expect(homePathFor(['OPERATOR'])).toBe('/work-orders')
  })
  it('纯质检直达质检判定', () => {
    expect(homePathFor(['QUALITY'])).toBe('/quality')
  })
  it('管理角色进工作台', () => {
    expect(homePathFor(['ADMIN'])).toBe('/dashboard')
    expect(homePathFor(['PRODUCTION_MANAGER', 'OPERATOR'])).toBe('/dashboard')
    expect(homePathFor(['READONLY'])).toBe('/dashboard')
  })
})

describe('canAccessMenu', () => {
  it('操作员不见计划/主数据/报表/集成', () => {
    expect(canAccessMenu('workOrders', ['OPERATOR'])).toBe(true)
    expect(canAccessMenu('trace', ['OPERATOR'])).toBe(true)
    expect(canAccessMenu('plans', ['OPERATOR'])).toBe(false)
    expect(canAccessMenu('master', ['OPERATOR'])).toBe(false)
    expect(canAccessMenu('integration', ['OPERATOR'])).toBe(false)
  })
  it('质检见质检/报表不见集成', () => {
    expect(canAccessMenu('quality', ['QUALITY'])).toBe(true)
    expect(canAccessMenu('reports', ['QUALITY'])).toBe(true)
    expect(canAccessMenu('integration', ['QUALITY'])).toBe(false)
  })
  it('ADMIN 全通；无角色不锁死（联调期）', () => {
    expect(canAccessMenu('integration', ['ADMIN'])).toBe(true)
    expect(canAccessMenu('plans', [])).toBe(true)
  })
})
