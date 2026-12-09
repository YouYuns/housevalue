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
  { value: 'ALL', label: '10~30평대' },
  { value: '45', label: '10평대' },
  { value: '59', label: '20평대' },
  { value: '84', label: '30평대' },
  { value: '101+', label: '40평대+' },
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

export function toPyeongLabel(areaType) {
  if (!areaType) return ''
  if (areaType <= 50) return '10평대(초소형)'
  if (areaType <= 68) return '20평대'
  if (areaType <= 92) return '30평대'
  return '40평대+'
}

export function toWalkMin(distM) {
  if (!distM) return null
  return Math.max(1, Math.round(distM / 75))
}
