import {mount} from '@vue/test-utils'
import {describe,it,expect,vi} from 'vitest'
import DevelopmentSource from './DevelopmentSource.vue'
vi.mock('@/state/session',()=>({session:{canAccess:()=>true}}))
describe('development source assessment',()=>{
  it('retains original long requirements and links to the candidate without copying external images',()=>{
    const long='验收内容'.repeat(40)
    const w=mount(DevelopmentSource,{props:{document:{styles:[],requirements:[],specifications:[],sourceCandidateId:'candidate-1',sourceTransferNote:'验收要求 0/1',sourceSnapshot:JSON.stringify({workspace:{name:'来源产品',conclusion:'开发折叠结构',simpleRiskNote:'已核对',requirements:[{id:'r',proposal:'折叠',standard:long}],sourceUrl:'https://example.com/reference',imageUrl:'https://example.com/competitor.jpg'}})}},global:{stubs:{RouterLink:{props:['to'],template:'<a :href="to"><slot/></a>'}}}})
    expect(w.text()).toContain(long);expect(w.text()).toContain('开发折叠结构');expect(w.text()).toContain('验收要求 0/1')
    expect(w.find('a').attributes('href')).toBe('/selection/candidates/candidate-1');expect(w.find('img').exists()).toBe(false)
  })
  it.each(['', 'invalid'])('handles historical missing or malformed snapshots (%s)',sourceSnapshot=>{
    const w=mount(DevelopmentSource,{props:{document:{styles:[],requirements:[],specifications:[],sourceCandidateId:'old',sourceSnapshot}},global:{stubs:{RouterLink:true}}})
    expect(w.get('summary').text()).toContain('转入时的候选评估')
    expect(w.findAll('dt').map(field=>field.text())).toEqual(['评估负责人','机会与依据','开发方向','风险初判依据'])
    expect(w.findAll('dd').map(field=>field.text())).toEqual(Array(4).fill('未填写'))
    w.unmount()
  })
})
