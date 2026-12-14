export interface Level {
  name: string
  min: number
  benefits: string
}
export function defaultRules() {
  return {
    sign: { points: 5, growth: 5 },
    checkin: { points: 10, growth: 10 },
    purchase: { points: 1, growth: 1 },
    levels: [
      { name: '城市新人', min: 0, benefits: '签到、打卡和消费累积成长值' },
      { name: '生活探索者', min: 100, benefits: '解锁探索者身份标识' },
      { name: '城市达人', min: 500, benefits: '解锁达人身份标识' },
    ] as Level[],
  }
}
export function member(levels: Level[], growth: number) {
  const current = levels.reduce((index, level, i) => (level.min <= growth ? i : index), 0)
  return { level: levels[current], next: levels[current + 1] }
}
export function validateRules(rules: ReturnType<typeof defaultRules>) {
  const valid = (n: number) => Number.isSafeInteger(n) && n >= 0 && n <= 99999
  if (![rules.sign, rules.checkin, rules.purchase].every((r) => valid(r.points) && valid(r.growth)))
    return false
  return (
    rules.levels.length > 0 &&
    rules.levels.every(
      (level, i) =>
        level.name.trim() &&
        level.benefits.trim() &&
        valid(level.min) &&
        (i ? level.min > rules.levels[i - 1].min : level.min === 0),
    )
  )
}
