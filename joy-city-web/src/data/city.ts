import { cityBook, type City } from '../stores/settings'

export const categories = ['美食', '玩乐', '旅行'] as const
export type Topic = (typeof categories)[number]

const originals = {
  coffee: '1509042239860-f550ce710b93',
  lake: '1470770841072-f978cf4d019e',
  grill: '1544025162-d76694265947',
  sky: '1519681393784-d120267933ba',
  eat: '1517248135467-4c7edcad34c4',
  forest: '1441974231531-c6227db76b6e',
  bread: '1509440159596-0249088772ff',
  live: '1514525253161-7a46d19cd819',
}
export type PhotoKey = keyof typeof originals
export const photo = (name: PhotoKey) =>
  'https://images.unsplash.com/photo-' + originals[name] + '?w=600'

export interface Shop {
  id: string
  name: string
  category: string
  picture: PhotoKey
  rating: number
  distance: number
  address: string
  hours: string
  product: string
  price: number
  original: number
  open: boolean
  description: string
}

export function shopsFor(city: City): Shop[] {
  const { street, mall, park, spot } = cityBook[city]
  const list: Array<Omit<Shop, 'open'>> = [
    {
      id: 'cafe',
      name: '木与光咖啡',
      category: '咖啡茶饮',
      picture: 'coffee',
      rating: 4.9,
      distance: 450,
      address: street + ' 18 号',
      hours: '09:00 – 20:00',
      product: '手作拿铁与今日甜点',
      price: 3200,
      original: 4800,
      description: '靠窗的高脚椅，阳光会落在杯沿上。可选择燕麦奶或纯牛奶。',
    },
    {
      id: 'grill',
      name: '火候炭烤小馆',
      category: '美食',
      picture: 'grill',
      rating: 4.8,
      distance: 920,
      address: mall + ' 东街 2 号',
      hours: '11:00 – 22:30',
      product: '招牌炭烤双人套餐',
      price: 13900,
      original: 19800,
      description: '牛肋条、烤时蔬配两份米饭，适合两个人的晚餐。',
    },
    {
      id: 'bistro',
      name: '木棉餐厅',
      category: '美食',
      picture: 'eat',
      rating: 4.7,
      distance: 1740,
      address: mall + ' 南区 2 层',
      hours: '11:30 – 21:30',
      product: '花园餐厅双人晚餐',
      price: 21900,
      original: 29800,
      description: '落地窗旁的双人位。主菜二选一，含前菜和两杯无酒精饮料。',
    },
    {
      id: 'bread',
      name: '早安面包房',
      category: '咖啡茶饮',
      picture: 'bread',
      rating: 4.9,
      distance: 1200,
      address: street + ' 西口 6 号',
      hours: '07:00 – 18:30',
      product: '现烤酸面包早餐',
      price: 2200,
      original: 3000,
      description: '每日两次出炉。面包切片后搭配黄油、果酱与一杯手冲。',
    },
    {
      id: 'live',
      name: '回声现场',
      category: '休闲娱乐',
      picture: 'live',
      rating: 4.6,
      distance: 2680,
      address: street + ' 文化里 A 座',
      hours: '18:00 – 23:00',
      product: '周末乐队现场单人票',
      price: 8800,
      original: 12000,
      description: '独立乐队小型现场，开演前半小时检票。',
    },
    {
      id: 'park',
      name: spot + ' · 自然漫游',
      category: '景点购票',
      picture: 'forest',
      rating: 4.8,
      distance: 5600,
      address: spot + ' 游客中心',
      hours: '08:30 – 17:00',
      product: '景区漫游单人票',
      price: 3600,
      original: 5000,
      description: '按预约日期到场，凭核销码参加导览。',
    },
    {
      id: 'walk',
      name: park + ' · 摄影漫步',
      category: '景点购票',
      picture: 'lake',
      rating: 4.7,
      distance: 3150,
      address: park + ' 正门',
      hours: '09:00 – 16:30',
      product: '城市摄影小团',
      price: 6900,
      original: 9800,
      description: '沿公园取景点步行，包含约一小时的摄影讲解，不含器材。',
    },
    {
      id: 'sport',
      name: '新羽运动中心',
      category: '运动场馆',
      picture: 'sky',
      rating: 4.9,
      distance: 1580,
      address: mall + ' 体育公园',
      hours: '09:00 – 22:00',
      product: '羽毛球场 1 小时',
      price: 4800,
      original: 4800,
      description: '室内塑胶球场，配备储物柜与更衣室，可按小时预约。',
    },
  ]
  return list.map((shop) => ({ ...shop, open: true }))
}
export interface Article {
  cover?: string|null
  coverId?: number|null
  revision?: number
  publishedAt?: number
  city?: string
  id: string
  title: string
  subtitle: string
  body: string
  category: string
  featured: boolean
  published: boolean
}
export function articlesFor(city: City): Article[] {
  const { street, park, spot } = cityBook[city]
  return [
    {
      id: 'friday',
      title: '悦享星期五',
      subtitle: '每周五晚 8 点开抢，最高立减 100 元',
      category: '限时活动',
      body: '在抢券中心选一张喜欢的消费券。每个批次限领一张，在下单页选择符合门槛的优惠券，支付后即可查看消费凭证。\n\n本期开放餐饮、咖啡和周末玩乐优惠，平台券与门店券不可叠加。',
      featured: true,
      published: true,
    },
    {
      id: 'news',
      title: '城市快讯',
      subtitle: street + '街区漫步路线',
      category: '街区指南',
      body:
        street +
        '沿街的咖啡馆、书店和小吃店适合慢慢逛。打开生活地图，收藏感兴趣的店铺，安排一条自己的散步路线。',
      featured: true,
      published: true,
    },
    {
      id: 'go',
      title: '周末去哪儿',
      subtitle: park + '漫步，和城市来一次约会',
      category: '周末指南',
      body:
        '慢慢走过' +
        park +
        '，在树荫里找一张长椅。下午到' +
        street +
        '喝咖啡，傍晚回到街头找一家小馆。\n\n如果还有半天时间，可以去' +
        spot +
        '拍照。打开城市探索，收藏你喜欢的地点。',
      featured: true,
      published: true,
    },
    {
      id: 'read',
      title: '城市阅读日',
      subtitle: '周六下午，带一本喜欢的书来交换',
      category: '城市热点',
      body: '本周阅读主题是「我生活的街道」。在社区图书室交换一本书，写下你对这座城市的第一印象。',
      featured: false,
      published: true,
    },
  ]
}
export interface Note {
  id: string
  title: string
  author: string
  content: string
  image: string
  topic: Topic
  height: number
  likes: number
  near: boolean
  shop?: string
  owner?: string
  hidden?: boolean
}
export function notesFor(city: City): Note[] {
  const { street, mall, park } = cityBook[city]
  const data: [PhotoKey, string, string, Topic, string, number, number, string?][] = [
    [
      'coffee',
      street + '散步，拐进一家有阳光的小咖啡馆',
      '小满在' + city,
      '美食',
      '靠窗的位置刚好能看见街角，点了热拿铁，坐到阳光慢慢移到对面墙上。\n\n适合带本书，一个人来。下午三点那张靠窗的桌子，连影子都很温柔。',
      320,
      186,
      'cafe',
    ],
    [
      'lake',
      '从' + city + '出发，想去看山和湖',
      '阿川的相机',
      '旅行',
      '这次没赶着走完全程，沿着水边慢慢走。带个保温杯，挑一处能看见湖面的长椅，等风停下来。',
      242,
      92,
      'walk',
    ],
    [
      'grill',
      city + '的夜晚，就该和朋友一起吃烤肉！',
      '圆圆吃不饱',
      '美食',
      '今天最喜欢焦边的那一口，配上生菜和蒜片，再点一份凉面，四个人吃得刚刚好。',
      298,
      305,
      'grill',
    ],
    [
      'sky',
      '冬夜追星，拍到了满天星光',
      '北方小鹿',
      '玩乐',
      '下雪后约朋友去拍照，带了一条橘色围巾，在一片白色里特别显眼。分享我的冬日配色。',
      262,
      128,
    ],
    [
      'eat',
      mall + '约会餐厅，晚餐时的灯光太温柔',
      '小满在' + city,
      '美食',
      '喜欢这家的暖色吊灯和木桌，朋友生日我们选了角落的位置。',
      288,
      63,
      'bistro',
    ],
    [
      'forest',
      park + '散步日记｜森林里的一小时',
      '走走停停',
      '旅行',
      '戴上耳机走了十分钟，最后还是喜欢树叶的声音。',
      324,
      87,
      'park',
    ],
    [
      'bread',
      '为了这口刚出炉的面包，早起也值得',
      '圆圆吃不饱',
      '美食',
      '面包外皮脆脆的，掰开还有热气。最喜欢配一杯不加糖的咖啡。',
      238,
      39,
      'bread',
    ],
    [
      'live',
      '周五下班后，一起去听现场吧',
      '大可同学',
      '玩乐',
      '和朋友站在最后一排，反而能看清舞台上的灯光。安可曲全场都在唱。',
      278,
      75,
      'live',
    ],
  ]
  return data.map(([image, title, author, topic, content, height, likes, shop], i) => ({
    id: 'n' + i,
    title,
    author,
    topic,
    content,
    height,
    likes,
    shop,
    near: i % 3 !== 1,
    image: photo(image),
  }))
}
export const distance = (metres: number) =>
  metres < 1000 ? metres + ' m' : (metres / 1000).toFixed(1) + ' km'
