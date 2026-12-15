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
  it('handles historical missing or malformed snapshots',()=>{
    const w=mount(DevelopmentSource,{props:{document:{styles:[],requirements:[],specifications:[],sourceCandidateId:'old',sourceSnapshot:'invalid'}},global:{stubs:{RouterLink:true}}})
    expect(w.text()).toContain('来源评估');expect(w.text()).toContain('未填写')
  })
})
