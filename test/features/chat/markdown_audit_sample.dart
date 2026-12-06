/// One answer that uses every Markdown construct the chat must support.
const markdownAuditSample = r'''
# Heading 1
## Heading 2
### Heading 3
#### Heading 4
##### Heading 5
###### Heading 6

Plain **bold**, *italic*, _italic too_, __bold too__, ~~strike~~ and `inline code`.

Escaped \*not italic\* text.

- item one
  - nested item
- item two

1. first
2. second
   1. nested first

- [ ] todo open
- [x] done item

+ plus bullet

> quote line
> > nested quote

---
***

[link](https://example.com/link) and https://example.com/auto and <https://example.com/angle>.

| Name | Qty |
|:-----|----:|
| apple | 3 |

```dart
final x = 1;
```

Last line.
''';
