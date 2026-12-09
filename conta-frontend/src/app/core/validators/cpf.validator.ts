import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

export function sanitizeDigits(value: string): string {
  return value.replace(/\D/g, '').slice(0, 11);
}

export function formatCpf(value: string): string {
  const digits = sanitizeDigits(value);
  if (digits.length <= 3) {
    return digits;
  }
  if (digits.length <= 6) {
    return `${digits.slice(0, 3)}.${digits.slice(3)}`;
  }
  if (digits.length <= 9) {
    return `${digits.slice(0, 3)}.${digits.slice(3, 6)}.${digits.slice(6)}`;
  }
  return `${digits.slice(0, 3)}.${digits.slice(3, 6)}.${digits.slice(6, 9)}-${digits.slice(9, 11)}`;
}

export function maskCpfDisplay(value: string): string {
  const digits = sanitizeDigits(value);
  if (digits.length < 11) {
    return formatCpf(digits) || '000.000.000-00';
  }
  return `${digits.slice(0, 3)}.***.***-${digits.slice(9, 11)}`;
}

export function cpfElevenDigitsValidator(): ValidatorFn {
  return (control: AbstractControl): ValidationErrors | null => {
    const digits = sanitizeDigits(String(control.value ?? ''));
    if (digits.length === 0) {
      return null;
    }
    return digits.length === 11 ? null : { cpfIncompleto: true };
  };
}
