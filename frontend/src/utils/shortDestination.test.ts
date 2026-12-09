import { expect, it } from 'vitest'
import { shortDestination } from './shortDestination'
it.each([
  ['广东省东莞市南城街道合成路1号', '广东东莞'],
  ['广东 东莞市 合成路1号', '广东东莞'],
  ['北京市朝阳区合成路', '北京朝阳'],
  ['广西壮族自治区南宁市合成路', '广西南宁'],
  ['新疆维吾尔自治区乌鲁木齐市合成路', '新疆乌鲁木齐'],
  ['合成街道1号', ''], ['', ''],
])('abbreviates %s without including street information', (input, result) => {
  expect(shortDestination(input)).toBe(result)
})
