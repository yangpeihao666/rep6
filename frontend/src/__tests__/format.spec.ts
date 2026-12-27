// 状态文案 / 良品率 / CCP 判定 / 产能超载
import { describe, expect, it } from 'vitest'
import { isOverloaded, judgeCcp, percentText, statusText, statusTone, yieldRate } from '../utils/format'

describe('statusText/statusTone', () => {
  it('已知状态转中文', () => {
    expect(statusText('IN_PROGRESS')).toBe('生产中')
    expect(statusText('PENDING_APPROVAL')).toBe('待审批')
    expect(statusText('PASS')).toBe('合格')
  })
  it('未知状态原样展示，空值占位', () => {
    expect(statusText('SOME_NEW_STATE')).toBe('SOME_NEW_STATE')
    expect(statusText('')).toBe('—')
    expect(statusText(undefined)).toBe('—')
  })
  it('色调映射', () => {
    expect(statusTone('COMPLETED')).toBe('ok')
    expect(statusTone('FAILED')).toBe('danger')
    expect(statusTone('PAUSED')).toBe('warn')
    expect(statusTone('RUNNING')).toBe('info')
  })
})

describe('yieldRate/percentText', () => {
  it('良品率计算', () => {
    expect(yieldRate(95, 5)).toBeCloseTo(0.95)
    expect(yieldRate(100, 0)).toBe(1)
  })
  it('无产出返回 null 不误报 0%', () => {
    expect(yieldRate(0, 0)).toBeNull()
    expect(percentText(null)).toBe('—')
  })
  it('比率与百分数两种口径统一展示', () => {
    expect(percentText(0.965)).toBe('96.5%')
    expect(percentText(96.5)).toBe('96.5%')
  })
})

describe('judgeCcp', () => {
  it('限内合格，含边界', () => {
    expect(judgeCcp(75, 70, 80)).toMatchObject({ state: 'in', ok: true })
    expect(judgeCcp(70, 70, 80).ok).toBe(true)
    expect(judgeCcp(80, 70, 80).ok).toBe(true)
  })
  it('超上限/低下限判不合格（红闪触发条件）', () => {
    expect(judgeCcp(85, 70, 80)).toMatchObject({ state: 'over', ok: false })
    expect(judgeCcp(65, 70, 80)).toMatchObject({ state: 'under', ok: false })
  })
  it('单边限值', () => {
    expect(judgeCcp(90, 70, undefined).ok).toBe(true)
    expect(judgeCcp(60, 70, undefined).state).toBe('under')
    expect(judgeCcp(3, undefined, 4).ok).toBe(true)
  })
  it('未录入/无限制', () => {
    expect(judgeCcp(null, 70, 80)).toMatchObject({ state: 'unknown', ok: false })
    expect(judgeCcp(75, undefined, undefined)).toMatchObject({ state: 'unknown', ok: true })
  })
})

describe('isOverloaded', () => {
  it('显式标记', () => {
    expect(isOverloaded({ overloaded: true })).toBe(true)
    expect(isOverloaded({ overloaded: false })).toBe(false)
  })
  it('负荷率比率口径与百分数口径', () => {
    expect(isOverloaded({ loadRate: 1.2 })).toBe(true)
    expect(isOverloaded({ loadRate: 0.85 })).toBe(false)
    expect(isOverloaded({ loadRate: 120 })).toBe(true)
    expect(isOverloaded({ loadRate: 85 })).toBe(false)
  })
  it('计划量超产能', () => {
    expect(isOverloaded({ plannedQty: 1200, capacity: 1000 })).toBe(true)
    expect(isOverloaded({ plannedQty: 800, capacity: 1000 })).toBe(false)
  })
})
