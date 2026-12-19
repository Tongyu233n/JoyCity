import test from 'node:test'
import assert from 'node:assert/strict'
import { alternatives } from '../src/lib/alternative.ts'

test('候补替代场次只取前后一小时，优先同一时刻及低价，不修改原排期', () => {
  const slot = (id, hour, price, state = 'FREE') => ({
    id,
    courtId: id,
    start: '2026-12-20T' + hour + ':00:00+08:00',
    price,
    state,
  })
  const target = slot(1, 18, 6800, 'HELD')
  const slots = [
    target,
    slot(2, 17, 4800),
    slot(3, 18, 6800),
    slot(4, 16, 100),
    slot(5, 18, 5800),
    slot(6, 18, 3800, 'BLOCKED'),
    slot(7, 19, 6800),
  ]
  assert.deepEqual(
    alternatives(slots, target).map((s) => s.id),
    [5, 3, 2],
  )
  assert.deepEqual(
    slots.map((s) => s.id),
    [1, 2, 3, 4, 5, 6, 7],
  )
})
