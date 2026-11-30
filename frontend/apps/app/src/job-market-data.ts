/**
 * 岗位画像快照（生成文件，**不要手改**）。
 *
 * <p>来源：51job 列表接口的实时岗位数据，按关键词 × 城市抓取后离线算出来的需求画像。
 * 抓取日期 2026-11-30，覆盖 1501 条 JD（语料共 1505 条，余下的没进任何方向或没有全文）。
 * 改口径要回那边改，不要在这里补数字——手改一次之后这份文件就和真实数据对不上了。
 *
 * <p><b>为什么是快照而不是接口</b>：这是「只做展示」的看板，数字本身是某一天的截面，
 * 标上日期比做成"实时"更诚实。接后端时替换数据来源即可，页面结构不用动。
 */

/** 一条技能的需求度。三个数各回答一个不同的问法，别混用。 */
export interface JobMarketSkill {
  key: string
  name: string
  /** 出现在「任职要求」这类硬性段落里的比例。招人时必须会的口径。 */
  required: number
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
  /** 按需求强度降序，只留前 12 条。 */
  skills: JobMarketSkill[]
}

/** 整份快照。 */
export interface JobMarketSnapshot {
  /** 抓取日期（YYYY-MM-DD）。页面必须显示它，否则数字会被当成实时值。 */
  fetchedAt: string
  postings: number
  directions: JobMarketDirection[]
  /** 两个方向都点名的技能——跨方向学一次两边都算数。 */
  sharedSkills: { key: string; name: string; directions: number }[]
  /** 还没抓到的方向。列出来是为了让读者知道"没看到"不等于"没有需求"。 */
  pendingDirections: string[]
}

/** 岗位画像快照。 */
export const JOB_MARKET: JobMarketSnapshot = {
  fetchedAt: '2026-11-30',
  postings: 1501,
  directions: [
    {
      key: 'backend',
      name: '后端开发',
      postings: 209,
      cities: ['北京', '上海', '深圳', '杭州', '广州'],
      salaryMedian: 15500,
      salarySamples: 200,
      yearsMedian: 3,
      noExperienceRatio: 0.029,
      bachelorAbove: 0.938,
      degrees: [
        { label: '本科', ratio: 0.89 },
        { label: '大专', ratio: 0.053 },
        { label: '硕士', ratio: 0.048 },
        { label: '未写', ratio: 0.01 },
      ],
      skills: [
        {
          key: 'java',
          name: 'Java',
          required: 0.651,
          present: 0.933,
          demand: 0.757,
        },
        {
          key: 'spring',
          name: 'Spring 生态',
          required: 0.459,
          present: 0.727,
          demand: 0.562,
        },
        {
          key: 'mysql',
          name: 'MySQL',
          required: 0.378,
          present: 0.622,
          demand: 0.473,
        },
        {
          key: 'redis',
          name: 'Redis 与缓存',
          required: 0.335,
          present: 0.584,
          demand: 0.431,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.33,
          present: 0.507,
          demand: 0.399,
        },
        {
          key: 'microservice',
          name: '微服务与分布式',
          required: 0.301,
          present: 0.512,
          demand: 0.382,
        },
        {
          key: 'mq',
          name: '消息队列',
          required: 0.263,
          present: 0.469,
          demand: 0.343,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.196,
          present: 0.455,
          demand: 0.298,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.177,
          present: 0.488,
          demand: 0.298,
        },
        {
          key: 'mybatis',
          name: 'ORM / MyBatis',
          required: 0.239,
          present: 0.368,
          demand: 0.289,
        },
        {
          key: 'arch',
          name: '架构设计',
          required: 0.148,
          present: 0.517,
          demand: 0.282,
        },
        {
          key: 'oracle',
          name: 'Oracle / 国产库',
          required: 0.177,
          present: 0.316,
          demand: 0.231,
        },
      ],
    },
    {
      key: 'frontend',
      name: '前端开发',
      postings: 322,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都'],
      salaryMedian: 14500,
      salarySamples: 307,
      yearsMedian: 3,
      noExperienceRatio: 0.099,
      bachelorAbove: 0.829,
      degrees: [
        { label: '本科', ratio: 0.783 },
        { label: '大专', ratio: 0.168 },
        { label: '硕士', ratio: 0.047 },
        { label: '未写', ratio: 0.003 },
      ],
      skills: [
        {
          key: 'vue',
          name: 'Vue',
          required: 0.425,
          present: 0.652,
          demand: 0.513,
        },
        {
          key: 'js',
          name: 'JavaScript',
          required: 0.413,
          present: 0.584,
          demand: 0.479,
        },
        {
          key: 'react',
          name: 'React',
          required: 0.283,
          present: 0.453,
          demand: 0.349,
        },
        {
          key: 'html',
          name: 'HTML/CSS',
          required: 0.252,
          present: 0.398,
          demand: 0.307,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.171,
          present: 0.419,
          demand: 0.269,
        },
        {
          key: 'webpack',
          name: '构建与工程化',
          required: 0.202,
          present: 0.366,
          demand: 0.264,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.146,
          present: 0.435,
          demand: 0.259,
        },
        {
          key: 'responsive',
          name: '响应式与兼容',
          required: 0.143,
          present: 0.394,
          demand: 0.235,
        },
        {
          key: 'interaction',
          name: '交互设计',
          required: 0.115,
          present: 0.429,
          demand: 0.228,
        },
        {
          key: 'ts',
          name: 'TypeScript',
          required: 0.177,
          present: 0.276,
          demand: 0.215,
        },
        {
          key: 'java',
          name: 'Java',
          required: 0.161,
          present: 0.292,
          demand: 0.211,
        },
        {
          key: 'appperf',
          name: '客户端性能优化',
          required: 0.099,
          present: 0.304,
          demand: 0.175,
        },
      ],
    },
    {
      key: 'algorithm',
      name: '算法工程师',
      postings: 254,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都'],
      salaryMedian: 25000,
      salarySamples: 237,
      yearsMedian: 3,
      noExperienceRatio: 0.079,
      bachelorAbove: 0.965,
      degrees: [
        { label: '硕士', ratio: 0.524 },
        { label: '本科', ratio: 0.421 },
        { label: '大专', ratio: 0.031 },
        { label: '博士', ratio: 0.02 },
      ],
      skills: [
        {
          key: 'cpp',
          name: 'C/C++',
          required: 0.445,
          present: 0.61,
          demand: 0.51,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.433,
          present: 0.61,
          demand: 0.503,
        },
        {
          key: 'dl',
          name: '深度学习',
          required: 0.319,
          present: 0.476,
          demand: 0.38,
        },
        {
          key: 'cv',
          name: '计算机视觉',
          required: 0.287,
          present: 0.417,
          demand: 0.337,
        },
        {
          key: 'pytorch',
          name: 'PyTorch / TensorFlow',
          required: 0.232,
          present: 0.378,
          demand: 0.29,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.134,
          present: 0.421,
          demand: 0.246,
        },
        {
          key: 'ml',
          name: '机器学习',
          required: 0.193,
          present: 0.295,
          demand: 0.232,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.122,
          present: 0.295,
          demand: 0.191,
        },
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: 0.102,
          present: 0.303,
          demand: 0.176,
        },
        {
          key: 'pm',
          name: '项目管理',
          required: 0.059,
          present: 0.362,
          demand: 0.169,
        },
        {
          key: 'llm',
          name: '大模型 / LLM',
          required: 0.118,
          present: 0.236,
          demand: 0.162,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.11,
          present: 0.205,
          demand: 0.147,
        },
      ],
    },
    {
      key: 'test',
      name: '测试工程师',
      postings: 277,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都'],
      salaryMedian: 13250,
      salarySamples: 264,
      yearsMedian: 3,
      noExperienceRatio: 0.058,
      bachelorAbove: 0.853,
      degrees: [
        { label: '本科', ratio: 0.817 },
        { label: '大专', ratio: 0.144 },
        { label: '硕士', ratio: 0.036 },
        { label: '高中', ratio: 0.004 },
      ],
      skills: [
        {
          key: 'testcase',
          name: '测试设计与用例',
          required: 0.159,
          present: 0.661,
          demand: 0.34,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.209,
          present: 0.39,
          demand: 0.279,
        },
        {
          key: 'autotest',
          name: '自动化测试',
          required: 0.159,
          present: 0.401,
          demand: 0.248,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.137,
          present: 0.415,
          demand: 0.247,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.126,
          present: 0.419,
          demand: 0.242,
        },
        {
          key: 'testplatform',
          name: '测试平台与效能',
          required: 0.152,
          present: 0.39,
          demand: 0.239,
        },
        {
          key: 'perftest',
          name: '性能测试',
          required: 0.13,
          present: 0.296,
          demand: 0.191,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.155,
          present: 0.242,
          demand: 0.188,
        },
        {
          key: 'apitest',
          name: '接口测试',
          required: 0.13,
          present: 0.26,
          demand: 0.178,
        },
        {
          key: 'hardware',
          name: '硬件与电路',
          required: 0.126,
          present: 0.231,
          demand: 0.167,
        },
        {
          key: 'pm',
          name: '项目管理',
          required: 0.069,
          present: 0.307,
          demand: 0.157,
        },
        {
          key: 'java',
          name: 'Java',
          required: 0.105,
          present: 0.188,
          demand: 0.136,
        },
      ],
    },
    {
      key: 'ops',
      name: '运维工程师',
      postings: 248,
      cities: ['北京', '上海', '深圳', '杭州', '广州', '成都'],
      salaryMedian: 11000,
      salarySamples: 228,
      yearsMedian: 3,
      noExperienceRatio: 0.04,
      bachelorAbove: 0.675,
      degrees: [
        { label: '本科', ratio: 0.639 },
        { label: '大专', ratio: 0.321 },
        { label: '硕士', ratio: 0.036 },
        { label: '中技/中专', ratio: 0.004 },
      ],
      skills: [
        {
          key: 'sre',
          name: 'SRE / 稳定性',
          required: 0.302,
          present: 0.831,
          demand: 0.501,
        },
        {
          key: 'linux',
          name: 'Linux 与 Shell',
          required: 0.347,
          present: 0.581,
          demand: 0.439,
        },
        {
          key: 'monitor',
          name: '监控与可观测',
          required: 0.121,
          present: 0.629,
          demand: 0.305,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.153,
          present: 0.492,
          demand: 0.286,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.117,
          present: 0.496,
          demand: 0.267,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.169,
          present: 0.331,
          demand: 0.232,
        },
        {
          key: 'network',
          name: '网络与协议',
          required: 0.157,
          present: 0.278,
          demand: 0.205,
        },
        {
          key: 'docker',
          name: 'Docker 与容器',
          required: 0.097,
          present: 0.25,
          demand: 0.155,
        },
        {
          key: 'mysql',
          name: 'MySQL',
          required: 0.101,
          present: 0.226,
          demand: 0.15,
        },
        {
          key: 'secops',
          name: '安全运维',
          required: 0.073,
          present: 0.23,
          demand: 0.131,
        },
        {
          key: 'nginx',
          name: 'Nginx / 网关',
          required: 0.097,
          present: 0.185,
          demand: 0.13,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.081,
          present: 0.185,
          demand: 0.121,
        },
      ],
    },
    {
      key: 'data',
      name: '数据方向',
      postings: 191,
      cities: ['北京', '上海', '深圳', '杭州'],
      salaryMedian: 12500,
      salarySamples: 180,
      yearsMedian: 2,
      noExperienceRatio: 0.168,
      bachelorAbove: 0.895,
      degrees: [
        { label: '本科', ratio: 0.785 },
        { label: '硕士', ratio: 0.11 },
        { label: '大专', ratio: 0.089 },
        { label: '未写', ratio: 0.016 },
      ],
      skills: [
        {
          key: 'dataanalysis',
          name: '数据分析方法',
          required: 0.319,
          present: 0.838,
          demand: 0.517,
        },
        {
          key: 'python',
          name: 'Python',
          required: 0.204,
          present: 0.497,
          demand: 0.32,
        },
        {
          key: 'sql',
          name: 'SQL 与索引优化',
          required: 0.173,
          present: 0.461,
          demand: 0.286,
        },
        {
          key: 'bi',
          name: 'BI 与报表',
          required: 0.162,
          present: 0.487,
          demand: 0.285,
        },
        {
          key: 'teamwork',
          name: '沟通与协作',
          required: 0.115,
          present: 0.455,
          demand: 0.251,
        },
        {
          key: 'excel',
          name: 'Excel / SQL 工具',
          required: 0.147,
          present: 0.382,
          demand: 0.24,
        },
        {
          key: 'ownership',
          name: '责任心与自驱',
          required: 0.099,
          present: 0.419,
          demand: 0.227,
        },
        {
          key: 'pm',
          name: '项目管理',
          required: 0.079,
          present: 0.424,
          demand: 0.209,
        },
        {
          key: 'visual',
          name: '可视化',
          required: 0.089,
          present: 0.325,
          demand: 0.177,
        },
        {
          key: 'monitor',
          name: '监控与可观测',
          required: 0.016,
          present: 0.403,
          demand: 0.152,
        },
        {
          key: 'datagovernance',
          name: '数据治理',
          required: 0.068,
          present: 0.262,
          demand: 0.139,
        },
        {
          key: 'english',
          name: '英语能力',
          required: 0.058,
          present: 0.157,
          demand: 0.097,
        },
      ],
    },
  ],
  sharedSkills: [
    { key: 'teamwork', name: '沟通与协作', directions: 6 },
    { key: 'python', name: 'Python', directions: 5 },
    { key: 'ownership', name: '责任心与自驱', directions: 5 },
    { key: 'linux', name: 'Linux 与 Shell', directions: 4 },
    { key: 'java', name: 'Java', directions: 3 },
    { key: 'mysql', name: 'MySQL', directions: 2 },
    { key: 'sql', name: 'SQL 与索引优化', directions: 2 },
    { key: 'vue', name: 'Vue', directions: 2 },
    { key: 'dataanalysis', name: '数据分析方法', directions: 2 },
    { key: 'git', name: 'Git 与版本控制', directions: 2 },
  ],
  pendingDirections: [
    '客户端',
    '产品',
    '设计',
    '安全',
    '嵌入式',
    '全栈',
  ],
}
