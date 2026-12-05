import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shadcn_ui/shadcn_ui.dart';

import 'package:localmind/features/chat/providers/chat_providers.dart';
// Mind (T44): the words of the request, as in the panel.
import 'mind_tool_approval_body.dart';

/// Mind: shows the tool-approval dialog for the pending request in
/// [chatProvider] and closes exactly its own route when the request ends
/// (timeout, cancel, another chat). It never pops a route it does not own.
class MindToolApprovalHost extends ConsumerStatefulWidget {
  const MindToolApprovalHost({super.key, required this.child});

  final Widget child;

  @override
  ConsumerState<MindToolApprovalHost> createState() =>
      _MindToolApprovalHostState();
}

class _MindToolApprovalHostState extends ConsumerState<MindToolApprovalHost> {
  // The request the open dialog belongs to; null when no dialog is open.
  PendingToolApproval? _dialogApproval;
  // The route of that dialog, known after its first build.
  Route<Object?>? _dialogRoute;

  @override
  Widget build(BuildContext context) {
    ref.listen<PendingToolApproval?>(
      chatProvider.select((s) => s.pendingToolApproval),
      (previous, next) {
        if (_dialogApproval != null && !identical(_dialogApproval, next)) {
          _closeDialog();
        }
        if (next != null && _dialogApproval == null) {
          WidgetsBinding.instance.addPostFrameCallback((_) {
            if (!mounted || _dialogApproval != null) return;
            // Skip a request that ended before the frame came.
            if (!identical(
              ref.read(chatProvider).pendingToolApproval,
              next,
            )) {
              return;
            }
            _showDialog(next);
          });
        }
      },
    );
    return widget.child;
  }

  void _closeDialog() {
    final route = _dialogRoute;
    _dialogApproval = null;
    _dialogRoute = null;
    if (route != null && route.isActive) {
      route.navigator?.removeRoute(route, false);
    }
  }

  void _showDialog(PendingToolApproval approval) {
    _dialogApproval = approval;
    _dialogRoute = null;
    final l10n = AppLocalizations.of(context)!;
    final view = mindApprovalText(l10n, approval.toolCall);

    showShadDialog<bool>(
      context: context,
      barrierDismissible: false,
      builder: (dialogContext) {
        final route = ModalRoute.of<Object?>(dialogContext);
        if (identical(_dialogApproval, approval)) {
          _dialogRoute = route;
        } else if (route != null) {
          // The request ended before this dialog was first built: remove
          // this dialog's own route, nothing else.
          WidgetsBinding.instance.addPostFrameCallback((_) {
            if (route.isActive) route.navigator?.removeRoute(route, false);
          });
        }
        return ShadDialog.alert(
          title: Text(view.title),
          description: MindToolApprovalBody(
            view: view,
            arguments: approval.toolCall.arguments,
          ),
          actions: [
            ShadButton.outline(
              child: Text(l10n.mind_ask_deny),
              onPressed: () => Navigator.of(dialogContext).pop(false),
            ),
            ShadButton(
              child: Text(l10n.mind_ask_allow),
              onPressed: () => Navigator.of(dialogContext).pop(true),
            ),
          ],
        );
      },
    ).then((value) {
      // `ref.read` on an unmounted State throws.
      if (!mounted) return;
      if (identical(_dialogApproval, approval)) {
        _dialogApproval = null;
        _dialogRoute = null;
      }
      // The answer goes to its own request; the notifier ignores one whose
      // request already ended.
      ref.read(chatProvider.notifier).approveTool(value ?? false, approval);
    });
  }
}
