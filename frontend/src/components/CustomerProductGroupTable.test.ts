import { mount } from '@vue/test-utils'
import { expect,it } from 'vitest'
import CustomerProductGroupTable from './CustomerProductGroupTable.vue'
import type { CustomerProductGroup } from '@/api/customers'

it('selects only available matching children, renders partial parents and aligns readable child metadata',async()=>{
 const product={customerId:'c1',customerStatus:'ACTIVE',status:'ACTIVE',productName:'合成商品',supplyPrice:null,priceUnit:'套',skuCode:'客户SKU',customerProductCode:'独立客户编码'}
 const group={productId:'p1',parentName:'合成父体',totalChildCount:4,items:[{product:{...product,id:'a'},sourceStatus:'ACTIVE'},{product:{...product,id:'b'},sourceStatus:'ACTIVE'},{product:{...product,id:'c'},sourceStatus:'DISABLED'}]} as CustomerProductGroup
 const w=mount(CustomerProductGroupTable,{props:{groups:[group],selected:['a'],expanded:['p1'],selectable:true,writable:false,deletable:false,busy:false}})
 expect(w.text()).toContain('匹配 3 / 4 个子体');expect(w.text()).toContain('客户SKU');expect(w.text()).toContain('独立客户编码');expect(w.text()).toContain('未定价')
 expect(w.get('[aria-label="全选本页可下单商品"]').element).toHaveProperty('indeterminate',true)
 await w.get('[aria-label="勾选合成父体的可下单子体"]').setValue(true);expect(w.emitted('select')?.[0]).toEqual([['a','b'],true])
 expect(w.findAll('.tree-child input').at(-1)!.attributes('disabled')).toBeDefined()
 await w.get('.tree-toggle').trigger('click');expect(w.emitted('expand')?.[0]).toEqual(['p1']);w.unmount()
})
