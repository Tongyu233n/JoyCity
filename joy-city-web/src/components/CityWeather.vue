<script setup lang="ts">
import { ref, watch } from 'vue'
import { CloudSun } from '@lucide/vue'
import { useSettings } from '../stores/settings'
import { centers } from '../lib/places'
const p = useSettings()
const result = ref<{ temperature?: number; sky?: string; pm?: number; stamp?: string }>({})
const waiting = ref(true)
function name(code: number) {
  if (code === 0) return '晴'
  if (code < 4) return '多云'
  if (code <= 48) return '有雾'
  if (code <= 57) return '毛毛雨'
  if (code <= 67) return '有雨'
  if (code <= 77 || code === 85 || code === 86) return '有雪'
  return code < 90 ? '阵雨' : '雷雨'
}
watch(
  () => p.city,
  (city, _, cleanup) => {
    let disposed = false
    const [longitude, latitude] = centers[city],
      params = new URLSearchParams({
        latitude: String(latitude),
        longitude: String(longitude),
        timezone: 'Asia/Shanghai',
      })
    const cacheKey = 'joycity:weather:' + city
    result.value = {}
    waiting.value = true
    async function refresh() {
      const saved = sessionStorage.getItem(cacheKey)
      if (saved)
        try {
          const item = JSON.parse(saved)
          if (Date.now() - item.time < 20 * 60000) {
            result.value = item.data
            waiting.value = false
            return
          }
        } catch {
          sessionStorage.removeItem(cacheKey)
        }
      const forecast = async (url: string) => {
        const res = await fetch(url, {
          signal: AbortSignal.timeout(5500),
          referrerPolicy: 'no-referrer',
        })
        if (!res.ok) throw Error()
        return (await res.json()).current
      }
      const [weather, air] = await Promise.allSettled([
        forecast(
          'https://api.open-meteo.com/v1/forecast?' +
            params +
            '&current=temperature_2m,weather_code',
        ),
        forecast(
          'https://air-quality-api.open-meteo.com/v1/air-quality?' + params + '&current=pm2_5',
        ),
      ])
      if (disposed) return
      const w = weather.status === 'fulfilled' ? weather.value : null
      const a = air.status === 'fulfilled' ? air.value : null
      result.value = {
        temperature: Number.isFinite(w?.temperature_2m) ? Math.round(w.temperature_2m) : undefined,
        sky: w ? name(w.weather_code) : undefined,
        pm: Number.isFinite(a?.pm2_5) ? Math.round(a.pm2_5) : undefined,
        stamp: (w || a)?.time?.slice(-5),
      }
      waiting.value = false
      if (w || a)
        try {
          sessionStorage.setItem(cacheKey, JSON.stringify({ time: Date.now(), data: result.value }))
        } catch {}
    }
    void refresh()
    const timer = setInterval(() => {
      if (!document.hidden) void refresh()
    }, 20 * 60000)
    cleanup(() => {
      disposed = true
      clearInterval(timer)
    })
  },
  { immediate: true },
)
</script>
<template>
  <a
    class="climate"
    :href="
      'https://open-meteo.com/en/forecast?latitude=' +
      centers[p.city][1] +
      '&longitude=' +
      centers[p.city][0]
    "
    target="_blank"
    rel="noopener noreferrer"
    :title="'Open-Meteo · ' + p.city + ' ' + (result.stamp || '')"
  >
    <CloudSun :size="19" />
    <strong v-if="result.temperature !== undefined"
      >{{ result.sky }} {{ result.temperature }}°C</strong
    >
    <strong v-else>{{ waiting ? '查询天气中…' : p.city + '天气预报 ↗' }}</strong>
    <span v-if="result.pm !== undefined">PM₂.₅ {{ result.pm }} μg/m³</span>
    <small>Open-Meteo</small>
  </a>
</template>
<style scoped>
.climate {
  color: var(--deep);
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
  font-size: 12px;
  padding: 11px 10px;
  border-radius: 12px;
  background: var(--soft);
}
.climate small {
  font-size: 10px;
  color: var(--muted);
  margin-left: auto;
}
.climate strong {
  font-size: 13px;
}
</style>
