/**
 * 岗位画像快照（生成文件，**不要手改**）。
 *
 * <p>来源：51job 列表接口 + 腾讯招聘公开接口的实时岗位数据，按关键词 × 城市抓取后
 * 离线算出来的需求画像。
 * 抓取日期 2026-11-30，覆盖 3033 条 JD（语料共 3044 条，余下的没进任何方向或没有全文）。
 * 改口径要回那边改，不要在这里补数字——手改一次之后这份文件就和真实数据对不上了。
 *
 * <p><b>为什么是快照而不是接口</b>：这是「只做展示」的看板，数字本身是某一天的截面，
 * 标上日期比做成"实时"更诚实。接后端时替换数据来源即可，页面结构不用动。
 */

/** 一条技能的需求度。三个数各回答一个不同的问法，别混用。 */
export interface JobMarketSkill {
  key: string
  name: string
  /**
   * 出现在「任职要求」这类硬性段落里的比例。招人时必须会的口径。
   *
   * <p><b>可能为 null</b>：腾讯招聘接口只有一个正文字段、没有小标题，职责与要求混在
   * 一段里分不出来。分不出来就不给数——给个数读者就会拿去和别的方向比。
   */
  required: number | null
  /** 在任何段落出现过的比例（含职责描述）。用来判断这个技能聊得多不多。 */
  present: number
  /** 按段落权重折算后的需求强度：硬性 1.0 / 加分项 0.4 / 职责 0.35。**排序用它**。 */
  demand: number
}

/** 学历分布的一格。`未写` 是原帖没提学历，不是「不限」。 */
export interface JobMarketDegree {
  label: string
  ratio: number
}

/** 一个岗位方向（后端 / 前端 …）的画像。 */
export interface JobMarketDirection {
  key: string
  name: string
  /** 参与统计的 JD 条数（按岗位 ID 去重后，未按经验年限做二次筛选）。 */
  postings: number
  cities: string[]
  /** 月薪中位数，单位元。样本不够时为 null。 */
  salaryMedian: number | null
  /** 能算出薪资的条数——有些岗位写「面议」。 */
  salarySamples: number
  /** 经验要求的中位数，单位年。 */
  yearsMedian: number | null
  /** 「无需经验 / 经验不限」占比。 */
  noExperienceRatio: number
  /** 本科及以上占比（本科 + 硕士 + 博士）。 */
  bachelorAbove: number
  degrees: JobMarketDegree[]
  /** 能不能算「必备率」。false 时页面只显示提及率，不给必备列。 */
  requiredAvailable: boolean
  /** 能分清「职责 / 要求」段落的样本数。低于 20 条时 requiredAvailable 为 false。 */
  requiredSamples: number
  /** 按需求强度降序，只留前 12 条。 */
  skills: JobMarketSkill[]
}

/** 整份快照。 */
export interface JobMarketSnapshot {
  /** 抓取日期（YYYY-MM-DD）。页面必须显示它，否则数字会被当成实时值。 */
  fetchedAt: string
  postings: number
  /** 语料来自哪几个站、各多少条。口径不同的数据混在一起必须写清楚。 */
  sources: { name: string; postings: number }[]
  directions: JobMarketDirection[]
  /** 两个方向都点名的技能——跨方向学一次两边都算数。 */
  sharedSkills: { key: string; name: string; directions: number }[]
  /** 还没抓到的方向。列出来是为了让读者知道"没看到"不等于"没有需求"。 */
  pendingDirections: string[]
}

/** 岗位画像快照。 */
export const JOB_MARKET: JobMarketSnapshot = {
  fetchedAt: '2026-11-30',
  postings: 3033,
  sources: [
    { name: '前程无忧 51job', postings: 1954 },
    { name: '腾讯招聘', postings: 1090 },
  ],
  directions: [
    {
      key: 'backend',
      name: '后端开发',
      postings: 626,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '武汉', '重庆', '成都', '西安', '中国香港', '吉隆坡'],
      salaryMedian: 15500,
      salarySamples: 200,
      yearsMedian: 3,
      noExperienceRatio: 0.106,
      bachelorAbove: 0.947,
      requiredAvailable: true,
      requiredSamples: 175,
      degrees: [
        { label: '本科', ratio: 0.899 },
        { label: '大专', ratio: 0.053 },
        { label: '硕士', ratio: 0.048 },
      ],
      skills: [
        {
          key: 'java',
          name: 'Java',
          required: 0.777,
          present: 0.312,
          demand: 0.253,
        },
        {
          key: 'spring',
          name: 'Spring 生态',
          required: 0.549,
          present: 0.243,
          demand: 0.188,
        },
        {
          key: 'mysql',
          name: 'MySQL',
          required: 0.451,
          present: 0.208,
          demand: 0.158,
        },
        {
          key: 'redis',
          name: 'Redis 与缓存',
          required: 0.4,
          present: 0.233,
          demand: 0.158,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.394,
          present: 0.192,
          demand: 0.141,
        },
        {
          key: 'microservice',
          name: '微服务与分布式',
          required: 0.36,
          present: 0.252,
          demand: 0.156,
        },
        {
          key: 'mq',
          name: '消息队列',
          required: 0.314,
          present: 0.158,
          demand: 0.115,
        },
        {
          key: 'mybatis',
          name: 'ORM / MyBatis',
          required: 0.286,
          present: 0.123,
          demand: 0.097,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.234,
          present: 0.152,
          demand: 0.1,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.217,
          present: 0.115,
          demand: 0.081,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.211,
          present: 0.211,
          demand: 0.116,
        },
        {
          key: 'oracle',
          name: 'Oracle / 国产库',
          required: 0.211,
          present: 0.105,
          demand: 0.077,
        },
      ],
    },
    {
      key: 'frontend',
      name: '前端开发',
      postings: 335,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都', '武汉'],
      salaryMedian: 14500,
      salarySamples: 307,
      yearsMedian: 3,
      noExperienceRatio: 0.099,
      bachelorAbove: 0.832,
      requiredAvailable: true,
      requiredSamples: 275,
      degrees: [
        { label: '本科', ratio: 0.785 },
        { label: '大专', ratio: 0.168 },
        { label: '硕士', ratio: 0.047 },
      ],
      skills: [
        {
          key: 'vue',
          name: 'Vue',
          required: 0.498,
          present: 0.627,
          demand: 0.493,
        },
        {
          key: 'js',
          name: 'JavaScript',
          required: 0.484,
          present: 0.561,
          demand: 0.46,
        },
        {
          key: 'react',
          name: 'React',
          required: 0.331,
          present: 0.439,
          demand: 0.337,
        },
        {
          key: 'html',
          name: 'HTML/CSS',
          required: 0.295,
          present: 0.382,
          demand: 0.296,
        },
        {
          key: 'webpack',
          name: '构建与工程化',
          required: 0.236,
          present: 0.355,
          demand: 0.255,
        },
        {
          key: 'ts',
          name: 'TypeScript',
          required: 0.207,
          present: 0.266,
          demand: 0.207,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.2,
          present: 0.403,
          demand: 0.259,
        },
        {
          key: 'java',
          name: 'Java',
          required: 0.189,
          present: 0.281,
          demand: 0.203,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.171,
          present: 0.421,
          demand: 0.25,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: 0.167,
          present: 0.394,
          demand: 0.231,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: 0.135,
          present: 0.421,
          demand: 0.222,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.127,
          present: 0.188,
          demand: 0.137,
        },
      ],
    },
    {
      key: 'client',
      name: '客户端/移动端',
      postings: 31,
      cities: ['深圳', '上海', '广州', '杭州', '成都'],
      salaryMedian: null,
      salarySamples: 0,
      yearsMedian: null,
      noExperienceRatio: 0,
      bachelorAbove: 0,
      requiredAvailable: false,
      requiredSamples: 0,
      degrees: [
      ],
      skills: [
        {
          key: 'pm',
          name: '项目管理',
          required: null,
          present: 0.355,
          demand: 0.124,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: null,
          present: 0.323,
          demand: 0.113,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: null,
          present: 0.258,
          demand: 0.09,
        },
        {
          key: 'motion',
          name: '动效',
          required: null,
          present: 0.194,
          demand: 0.068,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: null,
          present: 0.194,
          demand: 0.068,
        },
        {
          key: 'arch',
          name: '架构设计',
          required: null,
          present: 0.161,
          demand: 0.056,
        },
        {
          key: 'agent',
          name: 'Agent / 应用编排',
          required: null,
          present: 0.161,
          demand: 0.056,
        },
        {
          key: 'appperf',
          name: '客户端性能优化',
          required: null,
          present: 0.161,
          demand: 0.056,
        },
        {
          key: 'monitor',
          name: '监控与可观测',
          required: null,
          present: 0.129,
          demand: 0.045,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: null,
          present: 0.129,
          demand: 0.045,
        },
        {
          key: 'prototype',
          name: '原型与工具',
          required: null,
          present: 0.097,
          demand: 0.034,
        },
        {
          key: 'sre',
          name: 'SRE / 稳定性',
          required: null,
          present: 0.097,
          demand: 0.034,
        },
      ],
    },
    {
      key: 'algorithm',
      name: '算法工程师',
      postings: 684,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都', '西安', '东京', '首尔', '中国香港'],
      salaryMedian: 24000,
      salarySamples: 397,
      yearsMedian: 3,
      noExperienceRatio: 0.143,
      bachelorAbove: 0.967,
      requiredAvailable: true,
      requiredSamples: 385,
      degrees: [
        { label: '硕士', ratio: 0.491 },
        { label: '本科', ratio: 0.455 },
        { label: '大专', ratio: 0.033 },
        { label: '博士', ratio: 0.021 },
      ],
      skills: [
        {
          key: 'python',
          name: 'Python',
          required: 0.468,
          present: 0.401,
          demand: 0.317,
        },
        {
          key: 'cpp',
          name: 'C/C++',
          required: 0.416,
          present: 0.327,
          demand: 0.271,
        },
        {
          key: 'dl',
          name: '深度学习',
          required: 0.34,
          present: 0.316,
          demand: 0.24,
        },
        {
          key: 'cv',
          name: '计算机视觉',
          required: 0.275,
          present: 0.231,
          demand: 0.184,
        },
        {
          key: 'pytorch',
          name: 'PyTorch / TensorFlow',
          required: 0.26,
          present: 0.253,
          demand: 0.188,
        },
        {
          key: 'ml',
          name: '机器学习',
          required: 0.244,
          present: 0.234,
          demand: 0.174,
        },
        {
          key: 'llm',
          name: '大模型 / LLM',
          required: 0.156,
          present: 0.417,
          demand: 0.205,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.145,
          present: 0.307,
          demand: 0.167,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.13,
          present: 0.175,
          demand: 0.114,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.112,
          present: 0.127,
          demand: 0.088,
        },
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: 0.091,
          present: 0.301,
          demand: 0.141,
        },
        {
          key: 'transformer',
          name: 'Transformer',
          required: 0.086,
          present: 0.094,
          demand: 0.065,
        },
      ],
    },
    {
      key: 'test',
      name: '测试工程师',
      postings: 479,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都'],
      salaryMedian: 13500,
      salarySamples: 417,
      yearsMedian: 3,
      noExperienceRatio: 0.06,
      bachelorAbove: 0.837,
      requiredAvailable: true,
      requiredSamples: 375,
      degrees: [
        { label: '本科', ratio: 0.791 },
        { label: '大专', ratio: 0.156 },
        { label: '硕士', ratio: 0.046 },
        { label: '高中', ratio: 0.002 },
      ],
      skills: [
        {
          key: 'hardware',
          name: '硬件与电路',
          required: 0.203,
          present: 0.261,
          demand: 0.198,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.197,
          present: 0.29,
          demand: 0.207,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.179,
          present: 0.378,
          demand: 0.233,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.173,
          present: 0.361,
          demand: 0.225,
        },
        {
          key: 'testcase',
          name: '测试设计与用例',
          required: 0.16,
          present: 0.549,
          demand: 0.278,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.157,
          present: 0.198,
          demand: 0.152,
        },
        {
          key: 'autotest',
          name: '自动化测试',
          required: 0.149,
          present: 0.296,
          demand: 0.183,
        },
        {
          key: 'testplatform',
          name: '测试平台与效能',
          required: 0.147,
          present: 0.303,
          demand: 0.183,
        },
        {
          key: 'perftest',
          name: '性能测试',
          required: 0.131,
          present: 0.253,
          demand: 0.157,
        },
        {
          key: 'english',
          name: '英语能力',
          required: 0.12,
          present: 0.184,
          demand: 0.129,
        },
        {
          key: 'apitest',
          name: '接口测试',
          required: 0.109,
          present: 0.171,
          demand: 0.117,
        },
        {
          key: 'java',
          name: 'Java',
          required: 0.099,
          present: 0.127,
          demand: 0.096,
        },
      ],
    },
    {
      key: 'ops',
      name: '运维工程师',
      postings: 381,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都', '阿姆斯特丹', '帕罗奥多'],
      salaryMedian: 11000,
      salarySamples: 340,
      yearsMedian: 3,
      noExperienceRatio: 0.066,
      bachelorAbove: 0.658,
      requiredAvailable: true,
      requiredSamples: 330,
      degrees: [
        { label: '本科', ratio: 0.625 },
        { label: '大专', ratio: 0.337 },
        { label: '硕士', ratio: 0.033 },
        { label: '中技/中专', ratio: 0.005 },
      ],
      skills: [
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.379,
          present: 0.556,
          demand: 0.417,
        },
        {
          key: 'sre',
          name: 'SRE / 稳定性',
          required: 0.324,
          present: 0.787,
          demand: 0.471,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.188,
          present: 0.47,
          demand: 0.283,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.17,
          present: 0.294,
          demand: 0.204,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.164,
          present: 0.478,
          demand: 0.275,
        },
        {
          key: 'network',
          name: '网络与协议',
          required: 0.164,
          present: 0.244,
          demand: 0.182,
        },
        {
          key: 'monitor',
          name: '监控与可观测',
          required: 0.139,
          present: 0.625,
          demand: 0.303,
        },
        {
          key: 'nginx',
          name: 'Nginx / 网关',
          required: 0.124,
          present: 0.189,
          demand: 0.139,
        },
        {
          key: 'mysql',
          name: 'MySQL',
          required: 0.121,
          present: 0.213,
          demand: 0.147,
        },
        {
          key: 'docker',
          name: 'Docker 与容器',
          required: 0.115,
          present: 0.231,
          demand: 0.149,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.1,
          present: 0.171,
          demand: 0.119,
        },
        {
          key: 'k8s',
          name: 'Kubernetes',
          required: 0.094,
          present: 0.176,
          demand: 0.118,
        },
      ],
    },
    {
      key: 'data',
      name: '数据方向',
      postings: 360,
      cities: ['北京', '上海', '深圳', '杭州', '成都', '广州', '郑州', '厦门', '南京', '济南', '重庆', '武汉'],
      salaryMedian: 12500,
      salarySamples: 180,
      yearsMedian: 2,
      noExperienceRatio: 0.176,
      bachelorAbove: 0.91,
      requiredAvailable: true,
      requiredSamples: 173,
      degrees: [
        { label: '本科', ratio: 0.798 },
        { label: '硕士', ratio: 0.112 },
        { label: '大专', ratio: 0.09 },
      ],
      skills: [
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: 0.358,
          present: 0.619,
          demand: 0.338,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.225,
          present: 0.269,
          demand: 0.172,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.191,
          present: 0.256,
          demand: 0.156,
        },
        {
          key: 'bi',
          name: 'BI 与报表',
          required: 0.179,
          present: 0.272,
          demand: 0.156,
        },
        {
          key: 'excel',
          name: 'Excel / SQL 工具',
          required: 0.162,
          present: 0.206,
          demand: 0.128,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.127,
          present: 0.286,
          demand: 0.149,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.11,
          present: 0.225,
          demand: 0.121,
        },
        {
          key: 'visual',
          name: '可视化',
          required: 0.098,
          present: 0.175,
          demand: 0.095,
        },
        {
          key: 'pm',
          name: '项目管理',
          required: 0.087,
          present: 0.389,
          demand: 0.169,
        },
        {
          key: 'datagovernance',
          name: '数据治理',
          required: 0.075,
          present: 0.153,
          demand: 0.079,
        },
        {
          key: 'english',
          name: '英语能力',
          required: 0.064,
          present: 0.089,
          demand: 0.054,
        },
        {
          key: 'ml',
          name: '机器学习',
          required: 0.052,
          present: 0.072,
          demand: 0.043,
        },
      ],
    },
    {
      key: 'security',
      name: '安全工程师',
      postings: 22,
      cities: ['深圳', '上海'],
      salaryMedian: null,
      salarySamples: 0,
      yearsMedian: null,
      noExperienceRatio: 0,
      bachelorAbove: 0,
      requiredAvailable: false,
      requiredSamples: 0,
      degrees: [
      ],
      skills: [
        {
          key: 'pm',
          name: '项目管理',
          required: null,
          present: 0.409,
          demand: 0.145,
        },
        {
          key: 'agent',
          name: 'Agent / 应用编排',
          required: null,
          present: 0.227,
          demand: 0.082,
        },
        {
          key: 'compliance',
          name: '合规与等保',
          required: null,
          present: 0.227,
          demand: 0.08,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: null,
          present: 0.182,
          demand: 0.066,
        },
        {
          key: 'compete',
          name: '竞品与市场',
          required: null,
          present: 0.182,
          demand: 0.066,
        },
        {
          key: 'arch',
          name: '架构设计',
          required: null,
          present: 0.182,
          demand: 0.066,
        },
        {
          key: 'growth',
          name: '增长与商业化',
          required: null,
          present: 0.136,
          demand: 0.048,
        },
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: null,
          present: 0.136,
          demand: 0.048,
        },
        {
          key: 'visualdesign',
          name: '视觉与规范',
          required: null,
          present: 0.091,
          demand: 0.034,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: null,
          present: 0.091,
          demand: 0.034,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: null,
          present: 0.091,
          demand: 0.034,
        },
        {
          key: 'prototype',
          name: '原型与工具',
          required: null,
          present: 0.091,
          demand: 0.032,
        },
      ],
    },
    {
      key: 'product',
      name: '产品经理',
      postings: 75,
      cities: ['深圳', '武汉', '广州', '北京', '上海', '杭州'],
      salaryMedian: null,
      salarySamples: 0,
      yearsMedian: 0,
      noExperienceRatio: 1,
      bachelorAbove: 0,
      requiredAvailable: false,
      requiredSamples: 0,
      degrees: [
      ],
      skills: [
        {
          key: 'pm',
          name: '项目管理',
          required: null,
          present: 0.627,
          demand: 0.219,
        },
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: null,
          present: 0.4,
          demand: 0.141,
        },
        {
          key: 'growth',
          name: '增长与商业化',
          required: null,
          present: 0.387,
          demand: 0.136,
        },
        {
          key: 'driver',
          name: '驱动与内核',
          required: null,
          present: 0.24,
          demand: 0.093,
        },
        {
          key: 'monitor',
          name: '监控与可观测',
          required: null,
          present: 0.227,
          demand: 0.08,
        },
        {
          key: 'agent',
          name: 'Agent / 应用编排',
          required: null,
          present: 0.2,
          demand: 0.07,
        },
        {
          key: 'compete',
          name: '竞品与市场',
          required: null,
          present: 0.147,
          demand: 0.051,
        },
        {
          key: 'ux',
          name: '用户体验',
          required: null,
          present: 0.133,
          demand: 0.047,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: null,
          present: 0.093,
          demand: 0.035,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: null,
          present: 0.08,
          demand: 0.028,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: null,
          present: 0.08,
          demand: 0.028,
        },
        {
          key: 'compliance',
          name: '合规与等保',
          required: null,
          present: 0.08,
          demand: 0.028,
        },
      ],
    },
    {
      key: 'design',
      name: 'UI/UX 设计',
      postings: 40,
      cities: ['成都', '深圳', '上海', '广州', '杭州'],
      salaryMedian: null,
      salarySamples: 0,
      yearsMedian: 0,
      noExperienceRatio: 1,
      bachelorAbove: 0,
      requiredAvailable: false,
      requiredSamples: 0,
      degrees: [
      ],
      skills: [
        {
          key: 'visualdesign',
          name: '视觉与规范',
          required: null,
          present: 0.55,
          demand: 0.192,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: null,
          present: 0.4,
          demand: 0.14,
        },
        {
          key: 'motion',
          name: '动效',
          required: null,
          present: 0.25,
          demand: 0.088,
        },
        {
          key: 'pm',
          name: '项目管理',
          required: null,
          present: 0.225,
          demand: 0.079,
        },
        {
          key: 'ux',
          name: '用户体验',
          required: null,
          present: 0.175,
          demand: 0.061,
        },
        {
          key: 'userresearch',
          name: '用户研究',
          required: null,
          present: 0.15,
          demand: 0.053,
        },
        {
          key: 'growth',
          name: '增长与商业化',
          required: null,
          present: 0.15,
          demand: 0.053,
        },
        {
          key: 'prototype',
          name: '原型与工具',
          required: null,
          present: 0.125,
          demand: 0.044,
        },
        {
          key: 'driver',
          name: '驱动与内核',
          required: null,
          present: 0.1,
          demand: 0.035,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: null,
          present: 0.075,
          demand: 0.026,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: null,
          present: 0.075,
          demand: 0.026,
        },
        {
          key: 'agent',
          name: 'Agent / 应用编排',
          required: null,
          present: 0.075,
          demand: 0.026,
        },
      ],
    },
  ],
  sharedSkills: [
    { key: 'pm', name: '项目管理', directions: 10 },
    { key: 'teamwork', name: '沟通与协作', directions: 8 },
    { key: 'dataanalysis', name: '数据分析方法', directions: 7 },
    { key: 'linux', name: 'Linux 与 Shell', directions: 6 },
    { key: 'ownership', name: '责任心与自驱', directions: 6 },
    { key: 'python', name: 'Python', directions: 5 },
    { key: 'arch', name: '架构设计', directions: 5 },
    { key: 'sql', name: 'SQL 与索引优化', directions: 5 },
    { key: 'responsive', name: '响应式与兼容', directions: 5 },
    { key: 'agent', name: 'Agent / 应用编排', directions: 5 },
    { key: 'monitor', name: '监控与可观测', directions: 5 },
    { key: 'sre', name: 'SRE / 稳定性', directions: 5 },
    { key: 'docs', name: '文档与表达', directions: 5 },
    { key: 'appperf', name: '客户端性能优化', directions: 4 },
    { key: 'growth', name: '增长与商业化', directions: 4 },
    { key: 'interaction', name: '交互设计', directions: 4 },
    { key: 'ux', name: '用户体验', directions: 4 },
    { key: 'driver', name: '驱动与内核', directions: 4 },
    { key: 'java', name: 'Java', directions: 3 },
    { key: 'highconcurrency', name: '高并发/高可用', directions: 3 },
    { key: 'redis', name: 'Redis 与缓存', directions: 3 },
    { key: 'mysql', name: 'MySQL', directions: 3 },
    { key: 'docker', name: 'Docker 与容器', directions: 3 },
    { key: 'prd', name: 'PRD 与需求文档', directions: 3 },
    { key: 'compete', name: '竞品与市场', directions: 3 },
    { key: 'cpp', name: 'C/C++', directions: 2 },
    { key: 'spring', name: 'Spring 生态', directions: 2 },
    { key: 'oracle', name: 'Oracle / 国产库', directions: 2 },
    { key: 'webpack', name: '构建与工程化', directions: 2 },
    { key: 'visual', name: '可视化', directions: 2 },
    { key: 'llm', name: '大模型 / LLM', directions: 2 },
    { key: 'testplatform', name: '测试平台与效能', directions: 2 },
    { key: 'network', name: '网络与协议', directions: 2 },
    { key: 'visualdesign', name: '视觉与规范', directions: 2 },
    { key: 'motion', name: '动效', directions: 2 },
    { key: 'compliance', name: '合规与等保', directions: 2 },
    { key: 'patterns', name: '设计模式', directions: 2 },
  ],
  pendingDirections: [
    '嵌入式',
    '全栈工程师',
  ],
}
