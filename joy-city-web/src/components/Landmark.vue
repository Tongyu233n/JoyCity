<script setup lang="ts">
import { useSettings } from '../stores/settings'
const p = useSettings()
</script>
<template>
  <svg viewBox="0 0 575 316" role="img" :aria-label="p.city + ' · ' + p.place.landmark" class="city-art">
    <circle cx="346" cy="154" r="135" fill="var(--sun)" />
    <path
      v-for="(x, i) in [44, 156, 410]"
      :transform="'translate(' + x + ',' + [96, 54, 82][i] + ')'"
      fill="#fff"
      d="M0 13Q1 2 19 5Q34 -25 66 3Q85 0 91 11Z"
      opacity=".8"
    />
    <g stroke="var(--roof)" fill="none" stroke-linecap="round" stroke-width="2.7">
      <path
        d="M252 67q10 -1 16 7q6 -12 16 -11M281 45q8 0 12 5q3 -7 14 -9M154 108q9 0 13 5q4 -10 13 -9"
      />
    </g>
    <path d="M30 238Q114 147 199 178T340 137T576 93V316H30Z" fill="var(--land)" opacity=".3" />
    <path
      d="M72 260L72 216H108V165H147V125H166V192H196V240H405V159H445V137H480V186H505V116H533V175H576V316H72Z"
      fill="var(--land)"
      opacity=".35"
    />
    <g v-if="p.city === '长春'" transform="translate(75 23)">
      <rect x="5" y="160" width="484" height="89" fill="var(--brick)" />
      <path d="M-8 165L9 139H481L499 165Z" fill="var(--roof)" />
      <rect x="8" width="475" height="7" y="169" fill="var(--cream)" />
      <g v-for="x in 23">
        <rect :x="x * 20 - 5" y="183" width="12" height="43" rx="6" fill="var(--glass)" />
        <rect :x="x * 20 - 6" y="205" width="14" height="3" fill="var(--cream)" />
      </g>
      <g v-for="x in [62, 378]" :transform="'translate(' + x + ',0)'">
        <rect y="110" width="58" height="135" fill="var(--cream)" />
        <path d="M-7 114L29 75L65 114Z" fill="var(--roof)" />
        <path d="M0 114H58V122H0Z" fill="var(--brick)" />
        <path d="M29 57V83" stroke="var(--roof)" stroke-width="3" />
        <circle cx="29" cy="58" r="4" fill="var(--brick)" />
        <rect v-for="j in 3" :x="j * 14 - 5" y="137" width="10" height="72" rx="5" fill="var(--glass)" />
        <rect y="174" width="58" height="7" fill="var(--brick)" />
      </g>
      <path
        d="M134 247V110 Q240 -4 356 110 V247Z"
        fill="var(--cream)"
        stroke="var(--brick)"
        stroke-width="10"
      />
      <path d="M129 111Q239 -8 361 111" stroke="var(--roof)" stroke-width="9" fill="none" />
      <path d="M156 237V164a89 80 0 0 1 178 0V237Z" fill="var(--glass)" />
      <path
        v-for="i in 7"
        :d="
          'M245 165L' +
          (245 + 90 * Math.cos((i * Math.PI) / 8)) +
          ' ' +
          (165 - 82 * Math.sin((i * Math.PI) / 8))
        "
        stroke="var(--cream)"
        stroke-width="3"
      />
      <path d="M179 165a66 58 0 0 1 132 0" stroke="var(--cream)" stroke-width="3" fill="none" />
      <rect x="143" y="157" width="204" height="34" rx="2" fill="var(--brick)" />
      <text x="245" y="182" font-size="24" text-anchor="middle" font-weight="900" fill="#fff6d5">
        长　春　站
      </text>
      <rect v-for="i in 7" :x="149 + i * 23" y="191" width="7" height="50" fill="var(--cream)" />
      <path d="M113 238H377L400 258H86Z" fill="var(--roof)" />
      <path d="M135 245H355M116 251H372" stroke="var(--cream)" stroke-width="3" />
    </g>
    <g v-else-if="p.city === '杭州'">
      <path d="M330 9V81" stroke="var(--roof)" stroke-width="5" />
      <g
        v-for="i in 5"
        :transform="'translate(330,' + (26 + i * 42) + ') scale(' + (0.48 + i * 0.14) + ',1)'"
      >
        <rect x="-69" width="138" height="43" fill="var(--brick)" />
        <rect v-for="j in 7" :x="-75 + j * 17" y="7" width="9" height="23" fill="var(--cream)" />
        <path d="M-119 -8Q-57 3 0 -39Q57 3 119 -8L96 9H-96Z" fill="var(--roof)" />
      </g>
    </g>
    <g v-else-if="p.city === '深圳'">
      <g
        v-for="(h, i) in [90, 135, 159, 120, 244, 176, 109, 142, 105]"
        :transform="'translate(' + (85 + i * 52) + ',266)'"
      >
        <path :d="'M0 0L17 -' + h + 'L46 -' + h * 0.8 + 'V0Z'" fill="var(--roof)" />
        <path :d="'M17 -' + h + 'L46 -' + h * 0.8 + 'V0H31Z'" fill="var(--glass)" />
        <path
          v-for="j in Math.floor(h * 0.057)"
          :d="'M12 -' + j * 12 + 'h27'"
          stroke="var(--cream)"
          stroke-width="3"
        />
      </g>
    </g>
    <g v-else>
      <g
        v-for="(x, i) in [168, 462, 315]"
        :transform="'translate(' + x + ',' + (i === 2 ? 0 : 82) + ')'"
      >
        <rect x="-91" y="147" width="182" height="125" fill="var(--brick)" />
        <path d="M-90 144Q-123 98 0 32Q123 98 90 144Z" fill="var(--roof)" />
        <path d="M-50 144Q-80 98 0 32Q80 98 50 144Z" fill="var(--glass)" />
        <path d="M0 8V35M-9 19H9" stroke="var(--roof)" stroke-width="4" />
        <rect
          v-for="j in 5"
          :x="-110 + j * 33"
          y="171"
          width="21"
          height="74"
          rx="11"
          fill="var(--cream)"
        />
      </g>
    </g>
    <path d="M0 316Q104 225 210 264Q297 296 416 251Q500 226 576 244V316Z" fill="var(--land)" />
    <g
      v-for="(x, i) in [57, 90, 132, 176, 460, 493, 527, 562]"
      :transform="'translate(' + x + ',' + (i % 2 ? 12 : 38) + ')'"
    >
      <path
        d="M0 148L-25 216H-14L-38 261H38L14 216H25Z"
        :fill="i % 3 === 0 ? 'var(--brick)' : 'var(--roof)'"
      />
      <path v-if="p.ice" d="M0 148L-17 197L0 189L16 198Z" fill="white" />
    </g>
    <path d="M0 316Q104 231 278 290Q404 331 576 226V316Z" fill="var(--glass)" />
    <path d="M145 316Q359 245 575 287V316Z" :fill="p.ice ? 'white' : 'var(--roof)'" />
    <g v-if="p.ice" fill="white">
      <circle v-for="i in 50" :cx="(i * 379) % 575" :cy="(i * 97) % 316" :r="(i % 3) + 1" />
    </g>
  </svg>
</template>
<style scoped>
.city-art {
  --sun: #ffb855;
  --brick: #d27752;
  --cream: #ffe6b3;
  --roof: #247569;
  --glass: #1e494a;
  --land: #61ab91;
}
:global(html.ice .city-art) {
  --sun: #fff;
  --brick: #639bd5;
  --cream: #edf7ff;
  --roof: #386a9b;
  --glass: #1e4275;
  --land: #9dbfdf;
}
</style>
