// 列表条件进 URL：序列化/解析往返
import { describe, expect, it } from 'vitest'
import { parseQuery, serializeQuery } from '../utils/urlState'

describe('serializeQuery', () => {
  it('默认值与空值不进 URL', () => {
    expect(serializeQuery({ status: '', page: 1, keyword: '面条' }, { status: '', page: 1, keyword: '' }))
      .toEqual({ keyword: '面条' })
  })
  it('非默认值全部序列化为字符串', () => {
    expect(serializeQuery({ status: 'PENDING', page: 3, onlyMine: true }, { status: '', page: 1, onlyMine: false }))
      .toEqual({ status: 'PENDING', page: '3', onlyMine: 'true' })
  })
})

describe('parseQuery', () => {
  const defaults = { status: '', page: 1, onlyMine: false }
  it('按默认类型还原', () => {
    expect(parseQuery({ status: 'PENDING', page: '3', onlyMine: 'true' }, defaults))
      .toEqual({ status: 'PENDING', page: 3, onlyMine: true })
  })
  it('缺失/非法回退默认', () => {
    expect(parseQuery({}, defaults)).toEqual(defaults)
    expect(parseQuery({ page: 'abc' }, defaults).page).toBe(1)
  })
  it('往返一致', () => {
    const state = { status: 'RELEASED', page: 2, onlyMine: true }
    expect(parseQuery(serializeQuery(state, defaults), defaults)).toEqual(state)
  })
})
