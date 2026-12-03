import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
  name: 'jsonBeautify',
  standalone: false
})
export class JsonBeautifyPipe implements PipeTransform {
  transform(val:any): unknown {
    try {
      let jsonObject = JSON.parse(val);
      return JSON.stringify(jsonObject, null, 4)
        .replace(/ /g, '&nbsp;')
        .replace(/\n/g, '<br/>');
    } catch (error) {
      return val;
    }
  }
}
