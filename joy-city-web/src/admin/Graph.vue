<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { init, use, type ECharts } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])
const props = defineProps<{ data: { name: string; value: number }[]; ice: boolean; merchant: boolean }>()
const el = ref<HTMLDivElement>()
let chart: ECharts | undefined
const observer = new ResizeObserver(() => {
  chart?.resize()
  draw()
})
function draw() {
  const narrow = (el.value?.clientWidth || 0) < 435
  chart?.setOption({
    animation: false,
    grid: { left: 35, right: 15, top: 25, bottom: narrow ? 55 : 35 },
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, renderMode: 'richText' },
    xAxis: {
      type: 'category',
      data: props.data.map((x) => x.name),
      axisTick: { show: false },
      axisLine: { show: false },
      axisLabel: { interval: 0, color: '#677385', rotate: narrow ? 40 : 0, fontSize: narrow ? 10 : 12 },
    },
    yAxis: {
      type: 'value',
      minInterval: props.merchant ? 0.01 : 1,
      splitLine: { lineStyle: { type: 'dashed', color: '#e9eaed' } },
      axisLabel: {
        color: '#677385',
        formatter: (n: number) => (Math.abs(n) >= 1000 ? +(n / 1000).toFixed(1) + 'k' : n),
      },
    },
    series: [
      {
        type: 'bar',
        name: props.merchant ? '实收（元）' : '营业门店（家）',
        data: props.data.map((x) => x.value),
        barMaxWidth: 33,
        label: { show: true, position: 'top', color: '#526175' },
        itemStyle: { color: props.ice ? '#489bea' : '#ff8756', borderRadius: [6, 6, 0, 0] },
      },
    ],
  })
}
onMounted(() => {
  chart = init(el.value)
  draw()
  observer.observe(el.value!)
})
watch(props, draw)
onBeforeUnmount(() => {
  observer.disconnect()
  chart?.dispose()
})
</script>
<template>
  <div
    ref="el"
    class="graph"
    role="img"
    :aria-label="data.map((x) => x.name + ' ' + x.value).join('，')"
  />
</template>
<style scoped>
.graph {
  width: 100%;
  height: 225px;
}
</style>
