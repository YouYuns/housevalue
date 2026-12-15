export const STORAGE_KEY = 'housevalue_saved_profile_v1'
export const AUTH_TOKEN_KEY = 'zippin_auth_token_v1'

export const DEFAULT_FORM = {
  cashManwon: 12000,
  annualIncomeManwon: 6500,
  existingMonthlyDebtManwon: 0,
  monthlySavingManwon: 150,
  yearsLater: 0,
  housePriceGrowthRate: 2.0,
  savingReturnRate: 3.5,
  incomeGrowthRate: 3.0,
  mortgageInterestRate: 4.2,
  firstTimeBuyer: true,
  policyLoanEligible: false,
  loanPolicyCode: 'STANDARD_MORTGAGE',
  mode: 'RESIDENCE',
  areaFilter: 'ALL',
  regionPrefix: '',
  minHouseholds: 0,
  maxSubwayDistM: 0,
  minParking: 0,
  maxBuildAge: 0,
  elemOnly: false,
  workplaceQuery: '',
}

export const EXAMPLE_PROMPTS = [
  '현금 8천, 연봉 5500, 월 150 저축, 3년 뒤 서울 20평대',
  '현금 2억, 부부합산 1억 2천, 경기 30평대 투자',
  '생애최초 신혼, 현금 1억, 연봉 7천, 지금 서울',
  '5년 뒤에는 어디까지 살 수 있어?',
]

export const REGION_OPTIONS = [
  { value: '', label: '수도권 전체' },
  { value: '11', label: '서울' },
  { value: '41', label: '경기' },
  { value: '28', label: '인천' },
]

export const AREA_OPTIONS = [
  { value: 'ALL', label: '공급 10~30평대', sqmLabel: '전용 39~84㎡' },
  { value: '39', label: '공급 10평대', sqmLabel: '전용 ~44㎡' },
  { value: '49', label: '공급 20평형', sqmLabel: '전용 49㎡' },
  { value: '59', label: '공급 24평형', sqmLabel: '전용 59㎡' },
  { value: '20s', label: '공급 20평대 전체', sqmLabel: '전용 49~59㎡' },
  { value: '84', label: '공급 30평대', sqmLabel: '전용 74~84㎡' },
  { value: '101+', label: '공급 40평대+', sqmLabel: '전용 101㎡+' },
]

export const WORKPLACE_OPTIONS = [
  { value: '', label: '미지정' },
  { value: '마곡', label: '마곡' },
  { value: '강남', label: '강남' },
  { value: '여의도', label: '여의도' },
  { value: '광화문', label: '광화문' },
  { value: '가산·구로', label: '가산·구로' },
  { value: '판교', label: '판교' },
  { value: '성수', label: '성수' },
  { value: '잠실', label: '잠실' },
  { value: '상암', label: '상암' },
]

export const MODE_OPTIONS = [
  { value: 'RESIDENCE', label: '쾌적한 실거주', desc: '신축·주차·지하주차장·계단식 우대 (노후 구축 감점)' },
  { value: 'STEP_UP', label: '갈아타기·환금성', desc: '거래량·1,000세대+ 대단지·전세가율·상급지 국평 우대' },
  { value: 'FAMILY_EDU', label: '아이·학군', desc: '초품아·학원가 밀집·명문학군·안전한 대단지 우대' },
  { value: 'COMMUTE', label: '출퇴근·역세권', desc: '내 직장 최단거리·초역세권·환승·황금노선 우대' },
  { value: 'INVESTMENT', label: '미래가치·재건축', desc: '30년+ 재건축·GTX/철도·AI 대형호재·저평가 우대' },
]

export const POLICY_OPTIONS = [
  { code: 'STANDARD_MORTGAGE', label: '시중 주담대 (6억)' },
  { code: 'NEWBORN_SPECIAL', label: '신생아 특례 (4억)' },
  { code: 'NEWLYWED_DIDIMDOL', label: '신혼 디딤돌 (3.2억)' },
  { code: 'FIRST_HOME_DIDIMDOL', label: '생애최초 디딤돌 (2.4억)' },
  { code: 'BOGEUMJARI', label: '보금자리론 (4.2억)' },
]

export function formatMoney(manwon) {
  if (manwon == null) return '-'
  const eok = Math.floor(manwon / 10000)
  const rest = manwon % 10000
  if (eok === 0) return `${manwon.toLocaleString()}만 원`
  if (rest === 0) return `${eok}억`
  return `${eok}억 ${rest.toLocaleString()}만`
}

export function toApproxPyeong(areaType) {
  if (!areaType) return null
  // 한국 아파트 평균 전용률(~75%) 기준 공급 평형 환산 (예: 41㎡→17평, 44㎡→18평, 49㎡→20평, 59㎡→24평, 84㎡→34평)
  return Math.max(8, Math.round(areaType * 0.4033))
}

export function formatArea(areaType, unit = 'pyeong') {
  if (!areaType) return ''
  const py = toApproxPyeong(areaType)
  if (unit === 'sqm') {
    return `전용 ${areaType}㎡ (공급 ${py}평형)`
  }
  return `공급 ${py}평형 (전용 ${areaType}㎡)`
}

export function formatAreaShort(areaType, unit = 'pyeong') {
  if (!areaType) return ''
  const py = toApproxPyeong(areaType)
  if (unit === 'sqm') return `전용${areaType}㎡`
  return `공급${py}평`
}

export function toPyeongLabel(areaType, unit = 'pyeong') {
  return formatArea(areaType, unit)
}

export function toWalkMin(distM) {
  if (!distM) return null
  return Math.max(1, Math.round(distM / 75))
}
