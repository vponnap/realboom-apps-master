import { Pipe, PipeTransform } from '@angular/core';

@Pipe({
  name: 'emailMask',
  standalone: false
})
export class EmailMaskPipe implements PipeTransform {
  transform(plainText: string, flag: boolean): any {
    if (plainText) {
      if (flag) {
        let maskedSection = plainText.split("@");
        // a user part of one or two characters has nothing to hide, and slicing it would repeat its last character
        if (maskedSection[0].length < 3) {
          return plainText;
        }
        let mask1 = maskedSection[0].slice(2, maskedSection[0]?.length - 1);
        let visable1 = maskedSection[0].slice(0, 2);
        let visable2 = maskedSection[0].slice(maskedSection[0]?.length - 1, maskedSection[0]?.length);
        // let maskedSection2 = maskedSection[1].split('.');
        // let mask2 = maskedSection2[0].slice(1, -1);
        // let visable3 = maskedSection2[0].slice(0, 1);
        return visable1 + mask1.replace(/./g, '*') + visable2 + '@' + maskedSection[1];
      } else {
        return plainText;
      }

    } else {
      return;
    }
  }
}
