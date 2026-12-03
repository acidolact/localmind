// Mind: finds where the last list item (the streaming answer) starts.
import 'package:flutter/rendering.dart';
import 'package:flutter/widgets.dart';

/// Scroll offset at which the top edge of the last item of the list inside
/// [controller]'s scrollable touches the top of the viewport.
/// Returns null when the last item is not built or the list is not found.
double? mindAnswerTopOffset(ScrollController controller) {
  if (!controller.hasClients) return null;
  final root = controller.position.context.storageContext.findRenderObject();
  if (root == null) return null;

  RenderSliverMultiBoxAdaptor? list;
  void visit(RenderObject node) {
    if (list != null) return;
    if (node is RenderSliverMultiBoxAdaptor) {
      list = node;
      return;
    }
    node.visitChildren(visit);
  }

  visit(root);
  final found = list;
  if (found == null) return null;

  final last = found.lastChild;
  if (last == null) return null;
  final parentData = last.parentData;
  if (parentData is! SliverMultiBoxAdaptorParentData) return null;
  final index = parentData.index;
  // Mind: childManager is protected but only read here, to find the last item.
  // ignore: invalid_use_of_protected_member
  if (index == null || index + 1 != found.childManager.childCount) {
    return null;
  }
  return RenderAbstractViewport.of(last).getOffsetToReveal(last, 0.0).offset;
}
