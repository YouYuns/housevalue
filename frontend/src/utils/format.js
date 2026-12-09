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
  { value: 'ALL', label: '10~30평대', sqmLabel: '39~84㎡' },
  { value: '39', label: '10평대', sqmLabel: '~44㎡' },
  { value: '49', label: '20평', sqmLabel: '49㎡' },
  { value: '59', label: '24평', sqmLabel: '59㎡' },
  { value: '20s', label: '20평대 전체', sqmLabel: '49~59㎡' },
  { value: '84', label: '30평대', sqmLabel: '74~84㎡' },
  { value: '101+', label: '40평대+', sqmLabel: '101㎡+' },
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
  if (areaType <= 44) return 17
  if (areaType <= 54) return 20
  if (areaType <= 67) return 24
  if (areaType <= 78) return 30
  if (areaType <= 94) return 33
  if (areaType <= 109) return 40
  return 45
}

export function formatArea(areaType, unit = 'pyeong') {
  if (!areaType) return ''
  const py = toApproxPyeong(areaType)
  const pyText = py >= 45 ? '45평+' : `${py}평`
  if (unit === 'sqm') {
    return `전용 ${areaType}㎡ (약 ${pyText})`
  }
  return `${pyText}형 (전용 ${areaType}㎡)`
}

export function formatAreaShort(areaType, unit = 'pyeong') {
  if (!areaType) return ''
  const py = toApproxPyeong(areaType)
  if (unit === 'sqm') return `${areaType}㎡`
  return py >= 45 ? '45평+' : `${py}평`
}

export function toPyeongLabel(areaType, unit = 'pyeong') {
  return formatArea(areaType, unit)
}

export function toWalkMin(distM) {
  if (!distM) return null
  return Math.max(1, Math.round(distM / 75))
}
