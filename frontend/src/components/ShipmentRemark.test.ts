import { mount } from '@vue/test-utils'
import { defineComponent, ref } from 'vue'
import { describe, expect, it } from 'vitest'
import ShipmentRemark from './ShipmentRemark.vue'
import ShipmentRemarkEditor from './ShipmentRemarkEditor.vue'

describe('shipment remark formatting', () => {
  it('keeps old text, line breaks and markup literal even with invalid flags', () => {
    const text = '<img src=x onerror=alert(1)>\n**加急**'
    const view = mount(ShipmentRemark, { props: { text, format: '<b>' } })
    expect(view.element.textContent).toBe(text)
    expect(view.find('img, b, .is-red, .is-bold').exists()).toBe(false)
    expect(mount(ShipmentRemark, { props: { text: '  ' } }).text()).toBe('—')
  })

  it('styles only the selection, keeps adjacent content and clears without deleting text', async () => {
    const view = mount(defineComponent({
      components: { ShipmentRemarkEditor },
      setup: () => ({ text: ref('打包📦\n轻放'), flags: ref('') }),
      template: '<ShipmentRemarkEditor v-model="text" v-model:format="flags" />',
    }))
    const field = view.get('textarea')
    const buttons = view.findAll('button')
    await buttons[0]!.trigger('click')
    expect(view.get('[role=status]').text()).toContain('选中')
    field.element.setSelectionRange(0, 4)
    await buttons[0]!.trigger('click')
    await buttons[1]!.trigger('click')
    expect(view.get('.is-red.is-bold').text()).toBe('打包📦')
    field.element.setSelectionRange(7, 7)
    await field.trigger('beforeinput')
    await field.setValue('打包📦\n轻放！')
    expect(view.get('.is-red.is-bold').text()).toBe('打包📦')
    field.element.setSelectionRange(0, 4)
    await buttons[2]!.trigger('click')
    expect(view.find('.note-preview').exists()).toBe(false)
    expect(field.element.value).toBe('打包📦\n轻放！')
  })

  it('does not carry the old emphasis into a replacement of the entire note', async () => {
    const view = mount(ShipmentRemarkEditor, { props: { modelValue: '旧备注', format: '300' } })
    view.get('textarea').element.select()
    await view.get('textarea').trigger('beforeinput')
    await view.get('textarea').setValue('新内容')
    expect(view.emitted('update:format')).toEqual([['']])
  })
})
